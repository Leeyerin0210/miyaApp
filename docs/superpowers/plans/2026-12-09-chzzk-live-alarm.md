# 치지직 실시간 방송 알람 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 미야가 치지직에서 방송을 실제로 켠 순간, 방송 알림을 켜 둔 유저에게 알람(편성표 방송은 풀스크린 음성, 게릴라 방송은 유저 선택)을 울린다.

**Architecture:** Cloud Function `pollChzzkLive`가 1분마다 치지직 방송 상태를 조회해 Firestore `liveStatus/miya`에 기록하고, 꺼짐→켜짐 전이 때 FCM 토픽 `miya_live`로 데이터 메시지를 보낸다. 앱은 방송 알림을 켤 때만 FCM을 초기화해 토픽을 구독하고, 메시지를 받으면 기기 안에서 신선도·중복·방해금지·게릴라 설정을 판정해 기존 `AlarmService`나 일반 알림으로 울린다. 편성표 정각 예약 알람은 걷어낸다.

**Tech Stack:** Firebase Functions v2 (TypeScript, Node 22, vitest) · Firebase Admin SDK(Firestore, Messaging) · Android Kotlin/Compose/Hilt/Room · firebase-messaging-ktx (BOM 33.9.0) · JUnit4 + kotlinx-coroutines-test

**Spec:** `docs/superpowers/specs/2026-12-09-chzzk-live-alarm-design.md`

## Global Constraints

- FCM 토큰을 Firestore·로그·어떤 서버로도 보내지 않는다. `onNewToken`은 비워 둔다.
- `AndroidManifest`에 `firebase_messaging_auto_init_enabled=false`. 방송 알림을 켤 때만 토큰이 생긴다.
- 토픽 이름: `miya_live`. Firestore 상태 문서: `liveStatus/miya`.
- 메시지는 데이터 전용, `android.priority="high"`, `ttl=600s`. 필드: `type="live_start"`, `liveKey`, `scheduled("true"|"false")`, `title`, `openedAt`(epoch millis 문자열).
- Function: 리전 `asia-northeast3`, 주기 `every 1 minutes`, 시간대 `Asia/Seoul`, 파라미터 `CHZZK_CHANNEL_ID`.
- 재알림 방지 창 30분. 편성표 판정 창: 편성표 시작 ∈ [지금−60분, 지금+30분]. `schedules`의 `date`("yyyy-MM-dd")·`startTime`("HH:mm")은 KST다.
- 앱 신선도 한도 10분(`now − openedAt > 10분`이면 무시). 홈 배지는 `checkedAt`이 5분 넘게 오래되면 숨김.
- 게릴라 모드 기본값 `NOTIFICATION`. 값: `FULLSCREEN | NOTIFICATION | OFF`.
- Room 14 → 15. 파괴적 이관 금지, `MiyaDatabase.MIGRATIONS`에 추가.
- 처리방침 보호책임자 표기: "네무리아 미야 운영팀 / nemuriamiya@gmail.com".
- **치지직 채널 id**(미야)는 Task 2 전에 유저에게 받아 `CHZZK_CHANNEL_ID`와 `ChzzkLinks.CHANNEL_ID`에 넣는다. 추측하지 않는다.
- 미야 채널 id: `0954dd30ea5bb7e75a551b876f9de917` (채널명 "네무리아 미야", 2026-12-09 확인).
- 비공식 엔드포인트(2026-12-09 실측): `GET https://api.chzzk.naver.com/service/v1/channels/{channelId}` → `{"code":200,"content":{"channelId","channelName","openLive":boolean,...}}`. **`content.openLive`가 방송 상태의 기준이다**(true=OPEN, false=CLOSE). `polling/v2·v3/.../live-status`와 `service/v2·v3/.../live-detail`은 방송이 꺼져 있을 때 `content:null`을 돌려줘 오류와 구분되지 않으므로 상태 판정에 쓰지 않는다. 방송 제목은 이 응답에 없으므로 `liveTitle`은 OPEN일 때만 `polling/v2/channels/{id}/live-status`의 `content.liveTitle`을 한 번 더 시도하고, 실패하거나 null이면 ""로 둔다(상태 판정에는 영향 없음).

## Review Focus

1. **방송 중 치지직 오류·이상 응답** → 상태를 CLOSE로 바꾸지 않아야 한다. 바꾸면 다음 정상 응답 때 가짜 "방송 시작" 알람이 전원에게 간다. (Task 1 `오류_응답은_상태를_바꾸지_않는다`)
2. **Function은 UTC로 돈다** → 편성표 판정을 KST로 하지 않으면 9시간 어긋나 모든 방송이 게릴라로 분류된다. (Task 1 `KST_편성표를_UTC_서버에서도_찾는다`)
3. **기기가 꺼져 있다 늦게 받은 메시지** → 이미 한참 지난 방송 알람이 울리면 안 된다. (Task 5 `10분_지난_메시지는_무시한다`)
4. **같은 메시지 중복 수신** → 한 번만 울려야 한다. (Task 5 `같은_liveKey는_한_번만`)
5. **이전 버전에서 업데이트한 기기** → 예약돼 있던 편성표 정각 알람이 남아 실시간 알람과 이중으로 울리면 안 된다. (Task 7 `남은_정각_예약을_모두_취소한다`)

---

### Task 1: 서버 상태 전이 로직 (순수 함수)

**Files:**
- Create: `functions/package.json`, `functions/tsconfig.json`, `functions/.gitignore`(`lib/`, `node_modules/`)
- Create: `functions/src/liveState.ts`, `functions/src/scheduleMatch.ts`
- Test: `functions/test/liveState.test.ts`, `functions/test/scheduleMatch.test.ts`

**Interfaces:**
- Produces:
  ```ts
  type LiveStatus = "OPEN" | "CLOSE";
  interface LiveState { status: LiveStatus; liveTitle: string; openedAt: number | null; lastNotifiedAt: number | null; checkedAt: number }
  type FetchResult = { ok: true; status: LiveStatus; liveTitle: string } | { ok: false; reason: string };
  interface Decision { next: LiveState | null /* null = 쓰지 않음 */; notify: boolean }
  function decide(prev: LiveState | null, fetched: FetchResult, nowMs: number): Decision
  interface ScheduleDoc { date: string; startTime?: string; title: string }
  function findScheduleNear(schedules: ScheduleDoc[], nowMs: number): ScheduleDoc | null
  const RENOTIFY_WINDOW_MS = 30 * 60_000;
  ```

- [ ] **Step 1: `functions/` 스캐폴드** — `package.json`: `engines.node "22"`, deps `firebase-admin`, `firebase-functions`(v6+), devDeps `typescript`, `vitest`; scripts `build: tsc`, `test: vitest run`. `tsconfig` `outDir lib`, `module NodeNext`, `strict`.

- [ ] **Step 2: 실패하는 테스트 작성** — `liveState.test.ts`:
  - `첫_조회가_OPEN이면_알리지_않는다`: `decide(null, {ok:true,status:"OPEN",...}, t)` → `notify=false`, `next.status="OPEN"`, `next.openedAt=t`. (배포 직후 이미 방송 중이면 전원에게 울리지 않는다.)
  - `CLOSE에서_OPEN이면_알린다`: prev CLOSE, lastNotifiedAt null → `notify=true`, `next.openedAt=t`, `next.lastNotifiedAt=t`.
  - `30분_안에_다시_켜지면_알리지_않는다`: prev CLOSE, lastNotifiedAt = t−29분 → `notify=false`, `next.status="OPEN"`, `next.lastNotifiedAt` 그대로.
  - `30분_지나_다시_켜지면_알린다`: lastNotifiedAt = t−31분 → `notify=true`.
  - `OPEN에서_CLOSE면_상태만_바꾼다`: → `notify=false`, `next.status="CLOSE"`, `next.openedAt=null`.
  - `같은_상태면_checkedAt만_바꾼다`: prev OPEN → OPEN → `notify=false`, `next.checkedAt=t`, `openedAt` 그대로.
  - `오류_응답은_상태를_바꾸지_않는다`: `{ok:false}` → `{next:null, notify:false}`.
  
  `scheduleMatch.test.ts`:
  - `KST_편성표를_UTC_서버에서도_찾는다`: 편성표 `{date:"2026-12-09", startTime:"20:00"}`, now = `2026-12-09T11:05:00Z`(KST 20:05) → 찾음.
  - `60분_넘게_지난_편성표는_아니다`: now = KST 21:01 → null.
  - `30분_넘게_남은_편성표는_아니다`: now = KST 19:29 → null.
  - `시간_미정_편성표는_무시한다`: `startTime` 없음 → null.
  - `여럿이면_시작이_가장_가까운_것`.

- [ ] **Step 3: 실패 확인** — Run: `cd functions && npm install && npm test` / Expected: FAIL(모듈 없음)

- [ ] **Step 4: 구현** — `decide`는 위 표 그대로. `findScheduleNear`는 `date`+`startTime`을 `Asia/Seoul` 기준 epoch로 바꿔 비교한다. KST는 서머타임이 없으므로 `Date.parse(`${date}T${startTime}:00+09:00`)`로 충분하다.

- [ ] **Step 5: 통과 확인** — Run: `cd functions && npm test` / Expected: 12개 PASS

- [ ] **Step 6: Commit** — `git add functions && git commit -m "feat(functions): 치지직 방송 상태 전이와 편성표 판정을 만든다"`

### Task 2: 치지직 조회 클라이언트

**Files:**
- Create: `functions/src/chzzk.ts`
- Test: `functions/test/chzzk.test.ts`

**Interfaces:**
- Consumes: `FetchResult` (Task 1)
- Produces: `function fetchLiveStatus(channelId: string, fetchImpl?: typeof fetch): Promise<FetchResult>` — 절대 throw하지 않는다.

- [ ] **Step 1: 실제 응답 확인** — Run: `curl -s https://api.chzzk.naver.com/service/v1/channels/0954dd30ea5bb7e75a551b876f9de917 | head -c 800`. 꺼져 있을 때 `content.openLive:false`임을 확인하고(2026-12-09 실측과 같음) 그 모양을 픽스처로 쓴다. 켜져 있을 때의 `live-status` 제목 필드는 지금 확인할 수 없으므로 공개 라이브러리 기준(`content.liveTitle`) 픽스처를 쓰고 테스트 이름에 그렇게 밝힌다.

- [ ] **Step 2: 실패하는 테스트** — 가짜 `fetchImpl`로:
  - `openLive_true면_OPEN과_제목` → 채널 응답 openLive:true + live-status 제목 응답 → `{ok:true,status:"OPEN",liveTitle:"..."}`
  - `openLive_false면_CLOSE` (제목 요청을 하지 않는다)
  - `제목_조회가_실패해도_OPEN` (live-status가 500이나 content:null → liveTitle "")
  - `HTTP_오류면_ok_false` (status 500)
  - `형식이_다르면_ok_false` (채널 응답 `{content:null}`, `openLive`가 boolean이 아님)
  - `네트워크_예외면_ok_false` (fetchImpl이 throw)

- [ ] **Step 3: 실패 확인** — `npm test` FAIL
- [ ] **Step 4: 구현** — `User-Agent`는 일반 브라우저 문자열 대신 `"miya-live-check/1.0"`. 타임아웃 10초(`AbortSignal.timeout(10_000)`).
- [ ] **Step 5: 통과 확인** — `npm test` PASS
- [ ] **Step 6: Commit** — `feat(functions): 치지직 방송 상태를 조회한다`

### Task 3: `pollChzzkLive` 배선 + 상태 문서 규칙

**Files:**
- Create: `functions/src/poll.ts`(의존성 주입형 핵심), `functions/src/index.ts`(onSchedule 배선)
- Modify: `firebase.json`(`"functions": [{"source":"functions","codebase":"default","predeploy":["npm --prefix functions run build"]}]`, emulators에 `functions` 추가)
- Modify: `firestore.rules`(`match /liveStatus/{docId} { allow read: if request.auth != null; allow write: if false; }`)
- Test: `functions/test/poll.test.ts`, `tests/rules.test.mjs`

**Interfaces:**
- Consumes: `decide`, `findScheduleNear`, `fetchLiveStatus`
- Produces:
  ```ts
  interface PollDeps {
    fetchStatus(): Promise<FetchResult>;
    runTransaction<T>(fn: (state: LiveState | null, write: (s: LiveState) => void) => Promise<T>): Promise<T>;
    loadSchedulesAround(nowMs: number): Promise<ScheduleDoc[]>;
    send(payload: Record<string, string>): Promise<void>;
    now(): number;
  }
  function runPoll(deps: PollDeps): Promise<"notified" | "updated" | "skipped">
  ```

- [ ] **Step 1: 실패하는 테스트** (`poll.test.ts`, 가짜 deps):
  - `켜지면_한_번_보내고_lastNotifiedAt을_쓴다`: payload가 `{type:"live_start", liveKey:String(openedAt), scheduled:"false", title:<방송 제목>, openedAt:String(t)}`
  - `편성표_근처면_scheduled_true와_편성표_제목`
  - `전송이_실패하면_lastNotifiedAt을_쓰지_않는다`: send가 throw → status는 OPEN으로 쓰되 `lastNotifiedAt`은 이전 값. 결과 `"updated"`이고 예외를 다시 던진다(Function 로그에 남게).
  - `조회_실패면_아무것도_쓰지_않는다` → `"skipped"`, write 호출 0회.
- [ ] **Step 2: 실패 확인**
- [ ] **Step 3: 구현** — 전송은 트랜잭션 **밖에서** 한다(트랜잭션 재시도로 두 번 보내지 않게). 순서: 트랜잭션에서 상태를 쓰되 `notify`면 `lastNotifiedAt`은 비워 둔 채 쓰기 → 전송 → 성공하면 `lastNotifiedAt`만 갱신.
  `index.ts`: `onSchedule({schedule:"every 1 minutes", timeZone:"Asia/Seoul", region:"asia-northeast3", retryCount:0}, ...)`, `defineString("CHZZK_CHANNEL_ID")`. 메시징은 `getMessaging().send({topic:"miya_live", data, android:{priority:"high", ttl:600_000}})`. 편성표는 `schedules`에서 `date`가 어제~내일(KST)인 문서만 읽는다.
- [ ] **Step 4: 규칙 테스트 추가** (`tests/rules.test.mjs`): `liveStatus/miya`를 로그인 유저는 읽을 수 있다 / 비로그인은 못 읽는다 / 관리자도 못 쓴다.
- [ ] **Step 5: 통과 확인** — `cd functions && npm test` PASS, `cd tests && npm test` PASS
- [ ] **Step 6: Commit** — `feat(functions): 1분마다 치지직을 확인해 방송 시작을 토픽으로 알린다`

### Task 4: 게릴라 설정 저장 (Room 14 → 15)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Entities.kt` (`BroadcastSettingsEntity`에 `val guerrillaMode: String = "NOTIFICATION"`)
- Modify: `.../data/local/Database.kt` (version 15, `MIGRATION_14_15`)
- Modify: `.../domain/model/BroadcastAlarmModels.kt` (`enum class GuerrillaMode { FULLSCREEN, NOTIFICATION, OFF }`, `BroadcastAlarmSettings.guerrillaMode: GuerrillaMode = NOTIFICATION`)
- Modify: `.../domain/repository/Repositories.kt` (`suspend fun setGuerrillaMode(mode: GuerrillaMode)`)
- Modify: `.../data/repository/BroadcastSettingsRepositoryImpl.kt` (매핑, `setEnabled`/`setVoiceId`가 기존 guerrillaMode를 보존)
- Test: `app/src/androidTest/.../MiyaDatabaseMigrationTest.kt`, `app/src/test/.../domain/model/GuerrillaModeTest.kt`

**Interfaces:**
- Produces: `GuerrillaMode`, `GuerrillaMode.fromStored(raw: String?): GuerrillaMode`(모르는 값·null → `NOTIFICATION`), `BroadcastAlarmSettings.guerrillaMode`, `BroadcastSettingsRepository.setGuerrillaMode`

- [ ] **Step 1: 실패하는 테스트** — `GuerrillaModeTest`: `fromStored("FULLSCREEN")==FULLSCREEN`, `fromStored("garbage")==NOTIFICATION`, `fromStored(null)==NOTIFICATION`. 이관 테스트 `migrate14To15_방송_설정이_남고_게릴라는_알림만`: v14에 `(0, 1, 'voice-1')` 삽입 → 15로 이관 → `enabled=1`, `voiceId='voice-1'`, `guerrillaMode='NOTIFICATION'`.
- [ ] **Step 2: 실패 확인** — `./gradlew :app:testDebugUnitTest --tests '*GuerrillaModeTest'` FAIL
- [ ] **Step 3: 구현** — 이관: `ALTER TABLE broadcast_settings ADD COLUMN guerrillaMode TEXT NOT NULL DEFAULT 'NOTIFICATION'`. 스키마 `15.json`이 생성되면 커밋에 포함.
- [ ] **Step 4: 통과 확인** — 단위 테스트 PASS. 기기가 있으면 `./gradlew :app:connectedDebugAndroidTest --tests '*MiyaDatabaseMigrationTest'` PASS(없으면 그 사실을 보고에 적는다).
- [ ] **Step 5: Commit** — `feat: 편성표에 없는 방송을 어떻게 울릴지 저장한다`

### Task 5: 수신 판정 (순수 로직)

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/domain/model/LiveAlarm.kt`
- Test: `app/src/test/java/com/nemuria/miya/domain/model/LiveAlarmTest.kt`

**Interfaces:**
- Consumes: `BroadcastAlarmSettings`, `DndWindow`, `DndChecker.isBlocked`, `GuerrillaMode`
- Produces:
  ```kotlin
  data class LiveStartMessage(val liveKey: String, val scheduled: Boolean, val title: String, val openedAtMillis: Long)
  // LiveStartMessage.Companion.parse(data: Map<String, String>): LiveStartMessage? — type!="live_start"·필드 누락·숫자 아님 → null
  enum class LiveAlarmAction { FULLSCREEN, NOTIFICATION, IGNORE }
  object LiveAlarmDecider {
      const val FRESHNESS_MILLIS = 10 * 60_000L
      fun decide(msg: LiveStartMessage, lastHandledKey: String?, settings: BroadcastAlarmSettings,
                 windows: List<DndWindow>, now: LocalDateTime, nowMillis: Long): LiveAlarmAction
  }
  ```

- [ ] **Step 1: 실패하는 테스트**
  - `parse`: 정상 / `type` 다름 → null / `openedAt` 숫자 아님 → null / `scheduled`가 "true"만 true.
  - `편성표_방송은_풀스크린`
  - `게릴라는_설정을_따른다` (FULLSCREEN/NOTIFICATION/OFF→IGNORE 세 경우)
  - `10분_지난_메시지는_무시한다` (`nowMillis − openedAt = 10분+1ms` → IGNORE, 정확히 10분은 통과)
  - `같은_liveKey는_한_번만` (`lastHandledKey == msg.liveKey` → IGNORE)
  - `알림이_꺼져_있으면_무시`
  - `방해금지면_무시` (now가 활성 창 안)
- [ ] **Step 2: 실패 확인** — `./gradlew :app:testDebugUnitTest --tests '*LiveAlarmTest'` FAIL
- [ ] **Step 3: 구현** — 판정 순서는 스펙 §6.3 그대로(신선도 → 중복 → enabled → 방해금지 → scheduled/게릴라).
- [ ] **Step 4: 통과 확인**
- [ ] **Step 5: Commit** — `feat: 방송 시작 메시지를 받아 울릴지 판정한다`

### Task 6: FCM 수신 서비스와 토픽 구독

**Files:**
- Modify: `gradle/libs.versions.toml`(`firebase-messaging = { group = "com.google.firebase", name = "firebase-messaging-ktx" }`), `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml` (auto-init meta-data false, `<service android:name=".service.MiyaMessagingService" android:exported="false">` + `com.google.firebase.MESSAGING_EVENT` intent-filter)
- Create: `.../data/push/LivePushSubscription.kt`, `.../data/push/LiveKeyStore.kt`, `.../service/MiyaMessagingService.kt`, `.../service/LiveNotifier.kt`
- Modify: `.../receiver/AlarmReceiver.kt` (`startAlarmService`를 `AlarmServiceLauncher`로 옮겨 공유)
- Create: `.../service/AlarmServiceLauncher.kt`
- Create: `.../ui/ChzzkLinks.kt` (`const val CHANNEL_ID = "<유저에게 받은 값>"`, `fun Context.openChzzkChannel()`: 치지직 앱 딥링크 시도 후 `https://chzzk.naver.com/live/$CHANNEL_ID` 웹)

**Interfaces:**
- Consumes: `LiveStartMessage.parse`, `LiveAlarmDecider.decide` (Task 5), `BroadcastSettingsRepository`
- Produces:
  ```kotlin
  @Singleton class LivePushSubscription { suspend fun reconcile(enabled: Boolean): Boolean } // 실제 구독 상태가 enabled와 맞으면 true
  @Singleton class LiveKeyStore { fun last(): String?; fun save(key: String) }      // SharedPreferences "miya_live_push"
  object AlarmServiceLauncher { fun start(context: Context, alarmId: Int, title: String, voiceId: String, videoId: String?, snoozeUsedCount: Int) }
  const val LIVE_ALARM_ID = 900_001  // AlarmService에 넘기는 방송 알람 id. 유저 알람 id와 겹치지 않는 값
  ```

- [ ] **Step 1: 의존성·매니페스트 추가 후 빌드 확인** — Run: `./gradlew :app:compileDebugKotlin` / Expected: BUILD SUCCESSFUL
- [ ] **Step 2: `LivePushSubscription.reconcile` 구현** — ON: `isAutoInitEnabled=true` → `subscribeToTopic("miya_live").await()`. OFF: `unsubscribeFromTopic` → `deleteToken().await()` → `isAutoInitEnabled=false`. 실패하면 false 반환(예외 삼킴, 로그). 원하는 상태는 SharedPreferences `wanted_enabled`에 저장.
- [ ] **Step 3: `MiyaMessagingService` 구현** — `onNewToken`은 빈 본문(+ "서버로 보내지 않는다" 주석). `onMessageReceived`: parse → `runBlocking(Dispatchers.IO)`로 설정·방해금지 읽기(10초 제한 안이라 허용) → decide → FULLSCREEN이면 `AlarmServiceLauncher.start(this, LIVE_ALARM_ID, "미야 방송 시작: ${msg.title}", settings.voiceId, null, 0)`, NOTIFICATION이면 `LiveNotifier.show(msg.title)` → IGNORE가 아니면 `LiveKeyStore.save`.
- [ ] **Step 4: `LiveNotifier`** — 채널 id `live_start`, 이름 "방송 시작 알림", `IMPORTANCE_HIGH`. 제목 "미야 방송이 시작됐어요", 본문 `title`, 탭하면 `openChzzkChannel()`을 여는 PendingIntent.
- [ ] **Step 5: `AlarmReceiver`가 `AlarmServiceLauncher`를 쓰도록 바꾸고 빌드** — `./gradlew :app:compileDebugKotlin` SUCCESS, `./gradlew :app:testDebugUnitTest` 전부 PASS
- [ ] **Step 6: Commit** — `feat: 방송 시작 푸시를 받아 알람이나 알림으로 울린다`

### Task 7: 업데이트 직후 정각 예약 정리 + 구독 동기화

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/util/BroadcastAlarmScheduler.kt` (클래스 이름·`sync()` 시그니처 유지 — 호출처 6곳 변경 없음)
- Create: `.../util/LegacyBroadcastCleanup.kt`
- Test: `app/src/test/.../util/LegacyBroadcastCleanupTest.kt`

**Interfaces:**
- Consumes: `LivePushSubscription.reconcile`, `AlarmScheduler.cancelExact`
- Produces:
  ```kotlin
  class LegacyBroadcastCleanup(private val readIds: () -> Set<String>, private val clearIds: () -> Unit, private val cancel: (requestCode: Int) -> Unit) {
      fun run(): Int  // 취소한 개수
  }
  ```
  `BroadcastAlarmScheduler.sync()` = `LegacyBroadcastCleanup.run()` → `livePushSubscription.reconcile(settings.enabled)`. 편성표 읽기·`scheduleExact` 호출은 모두 삭제.

- [ ] **Step 1: 실패하는 테스트** — `남은_정각_예약을_모두_취소한다`: ids `{"a","b"}` → cancel이 `"a".hashCode()`, `"b".hashCode()`로 호출, clearIds 1회, 반환 2. `두_번째_실행은_아무것도_안_한다`: 빈 집합 → cancel 0회.
- [ ] **Step 2: 실패 확인** — `./gradlew :app:testDebugUnitTest --tests '*LegacyBroadcastCleanupTest'` FAIL
- [ ] **Step 3: 구현** — SharedPreferences `miya_broadcast_alarms`의 `scheduled_broadcast_ids`를 그대로 읽는다(기존 키). `ScheduleRepository` 의존을 생성자에서 뺀다.
- [ ] **Step 4: 통과 확인** — 단위 테스트 PASS, `./gradlew :app:compileDebugKotlin` SUCCESS
- [ ] **Step 5: Commit** — `refactor: 편성표 정각 알람을 걷어내고 방송 알림을 토픽 구독으로 바꾼다`

### Task 8: 설정·알람 탭 UI

**Files:**
- Modify: `.../ui/settings/BroadcastSettingsScreen.kt`, `.../ui/settings/SettingsViewModel.kt`
- Modify: 알람 탭 방송 알림 카드(`ui/alarm/` 안, "다음 방송까지" 문구가 있는 컴포저블)

**Interfaces:**
- Consumes: `BroadcastSettingsRepository.setGuerrillaMode`, `GuerrillaMode`
- Produces: `SettingsViewModel.setGuerrillaMode(mode: GuerrillaMode)`, UI 상태에 `subscriptionPending: Boolean`(원하는 상태와 `reconcile` 결과가 다를 때 true)

- [ ] **Step 1: 구현** — 방송 알림 화면에 `SettingsRow` "편성표에 없는 방송" → 선택 다이얼로그(풀스크린으로 울리기 / 알림만 받기 / 받지 않기). 방송 알림 스위치 아래 설명 "방송이 실제로 켜지면 울려요". `subscriptionPending`이면 스위치 옆에 "연결 대기 중". 알람 탭 카드 문구 "방송이 켜지면 알려 드려요". 색은 `MiyaTheme.colors` 역할만 쓴다.
- [ ] **Step 2: 확인** — `./gradlew :app:compileDebugKotlin` SUCCESS. 에뮬레이터에서 방송 알림 화면 스크린샷으로 새 행과 다이얼로그 확인.
- [ ] **Step 3: Commit** — `feat: 방송 알림 설정에 편성표에 없는 방송 선택을 더한다`

### Task 9: 홈 LIVE 배지 실연동

**Files:**
- Create: `.../domain/model/LiveBadge.kt`, `.../data/repository/LiveStatusRepository.kt`(Hilt 바인딩 포함)
- Modify: `.../ui/home/HomeViewModel.kt`, `.../ui/home/HomeScreen.kt:318-340`
- Test: `app/src/test/.../domain/model/LiveBadgeTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class LiveSnapshot(val status: String, val checkedAtMillis: Long)
  interface LiveStatusRepository { fun observe(): Flow<LiveSnapshot?> }   // liveStatus/miya 스냅샷 리스너(callbackFlow)
  object LiveBadge { const val STALE_MILLIS = 5 * 60_000L; fun isLive(s: LiveSnapshot?, nowMillis: Long): Boolean }
  ```
  `HomeUiState.isLive: Boolean`

- [ ] **Step 1: 실패하는 테스트** — `OPEN이고_신선하면_LIVE`, `CLOSE면_아님`, `null이면_아님`, `5분_넘게_갱신_안_되면_아님`(정확히 5분은 LIVE).
- [ ] **Step 2: 실패 확인** — `--tests '*LiveBadgeTest'` FAIL
- [ ] **Step 3: 구현** — `HomeViewModel`이 `observe()`와 1분 틱(`flow { while(true){ emit(now); delay(60_000) } }`)을 combine해 `isLive`를 낸다. `NextBroadcastCard`: `isLive`면 `SoftBadge("LIVE")`와 카드 탭 시 `openChzzkChannel()`, 아니면 배지를 숨기고 기존 동작 유지.
- [ ] **Step 4: 통과 확인** — 단위 테스트 PASS, 컴파일 SUCCESS. 에뮬레이터에서 콘솔로 `liveStatus/miya`의 `status`·`checkedAt`을 바꿔 배지가 즉시 바뀌는지 확인.
- [ ] **Step 5: Commit** — `feat: 홈 LIVE 배지가 실제 방송 상태를 따른다`

### Task 10: 처리방침·문서 갱신

**Files:**
- Modify: `.../ui/settings/InfoSettingsScreen.kt` (`PRIVACY_BODY`, 제목, 행 값, KDoc)
- Modify: `.../ui/settings/SettingsLinks.kt` (`SUPPORT_EMAIL = "nemuriamiya@gmail.com"`, KDoc)
- Modify: `.../domain/repository/AuthRepository.kt` 주석(푸시 토큰 언급)
- Modify: `docs/APP-OVERVIEW.md`, `docs/RELEASE-CHECKLIST.md`

- [ ] **Step 1: 개인정보 화면** — 행 "개인정보 처리 안내 · 저장하지 않음". 헤드라인 "이 앱은 개인정보를 저희 서버에 저장하지 않습니다." 본문은 스펙 §7.3-2의 항목을 순서대로 담는다: 처리하는 정보(익명 세션 id, 방송 알림을 켠 경우 기기 푸시 토큰) / 목적 / 보관(우리 서버 저장 없음, 토큰은 Google이 보관하고 알림을 끄면 삭제) / 위탁·국외 이전(Google LLC, 미국 등, 알림을 켤 때 전송) / 거부 방법과 불이익 / 기존 "기기 안에만 있는 것" 문단 유지 / 보호책임자 "네무리아 미야 운영팀 · nemuriamiya@gmail.com". 광고성 푸시를 보내지 않는다는 문장 포함.
- [ ] **Step 2: 문서** — 스펙 §9 목록 전부. `RELEASE-CHECKLIST.md`에 배포 절차 추가: Blaze 전환 → `firebase functions:config` 대신 `functions/.env`에 `CHZZK_CHANNEL_ID=` → `firebase deploy --only firestore:rules,functions` → Cloud Monitoring에서 `pollChzzkLive` 오류 알림 설정 → 앱 배포. "전제가 깨지는 순간"의 FCM 항목을 "토큰을 우리 서버에 저장하면"으로 좁힌다.
- [ ] **Step 3: 확인** — `./gradlew :app:compileDebugKotlin` SUCCESS, `grep -rn "수집하지 않" app/src/main` 결과가 새 문구와 모순되지 않는지 확인.
- [ ] **Step 4: Commit** — `docs: FCM을 쓰는 방송 알림에 맞춰 개인정보 안내와 문서를 고친다`

### Task 11: 테스트 전송 스크립트와 전체 검증

**Files:**
- Create: `scripts/send-test-live.mjs` (Admin SDK로 `miya_live`에 payload 전송. 인자: `--scheduled true|false --title "..." --ago-min N`)
- Modify: `scripts/README.md`

- [ ] **Step 1: 스크립트 작성** — `openedAt = now − agoMin분`, `liveKey`는 매번 새 값(`--key`로 고정 가능).
- [ ] **Step 2: 전체 빌드·테스트** — `cd functions && npm test` PASS · `cd tests && npm test` PASS · `./gradlew :app:testDebugUnitTest` PASS · `./gradlew :app:assembleDebug` SUCCESS
- [ ] **Step 3: 수동 시나리오** (스펙 §10의 1~8번). 에뮬레이터에서 앱을 종료한 상태로 1번을 재현한다. 결과(통과/불가 사유)를 PR 설명에 적는다.
- [ ] **Step 4: Commit** — `chore: 방송 시작 푸시 테스트 전송 스크립트를 더한다`
