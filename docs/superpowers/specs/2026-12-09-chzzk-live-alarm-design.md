# 치지직 실시간 방송 알람 (Chzzk Live Alarm) Design Spec

> 작성일: 2026-12-09
> 이전 설계: `2026-07-13-broadcast-voice-alarm-design.md` (편성표 정각 알람). 이 문서가 **알람이 울리는 시점**을 대체한다.

## 1. 목표

방송 알람이 **편성표에 적힌 시각**이 아니라 **미야가 치지직에서 실제로 방송을 켠 순간**에 울리게 한다.

지금 구조에서 생기는 문제:
- 방송은 정시에 켜지지 않는 경우가 많다(5~15분 지각). 정각 알람이 울려서 들어갔는데 방송이 꺼져 있는 것이 방송 알람에서 가장 나쁜 경험이다.
- 편성표에 없는 게릴라 방송은 알 길이 없다.
- 홈의 `LIVE` 배지는 실제 상태와 상관없는 고정 라벨이다.

## 2. 확정된 결정

- **감지는 서버가 한다.** Cloud Function이 1분마다 치지직에서 미야 채널의 방송 상태를 확인한다.
- **전달은 FCM 토픽으로 한다.** 꺼짐에서 켜짐으로 바뀌면 `miya_live` 토픽에 데이터 메시지 하나를 보낸다. **FCM 토큰은 우리 서버(Firestore 등)에 절대 저장하지 않는다.**
- **편성표 방송**(편성표 시각 근처에 켜진 방송)은 기존처럼 **풀스크린 음성 알람**으로 울린다.
- **게릴라 방송**(편성표에 없음)을 어떻게 울릴지는 **유저가 설정에서 고른다**: 풀스크린 / 일반 알림 / 끄기. 기본값은 일반 알림이다.
- **방해금지**는 지금처럼 기기 안에서 판정한다(`DndChecker`). 서버는 유저 설정을 모른다.
- **편성표 정각 예약 알람은 없앤다.** 편성표는 "다음 방송 예정" 정보와 편성표/게릴라 판정에만 쓴다.
- **홈 `LIVE` 배지는 실제 상태**를 보여 준다. 각 앱이 치지직을 직접 부르지 않고, Function이 기록한 Firestore 문서를 읽는다.
- **FCM은 옵트인이다.** "방송 알림 받기"를 켠 유저만 토큰이 생긴다(§7). 켜지 않은 유저는 지금과 똑같이 서버로 나가는 것이 익명 uid뿐이다.

## 3. 범위

### In scope
- `functions/` (새로 만듦): 예약 실행 Function `pollChzzkLive`.
- Firestore `liveStatus/miya` 문서 + 읽기 규칙.
- 앱: FCM 수신 서비스, 토픽 구독/해제, 게릴라 방송 설정, 홈 `LIVE` 배지 실연동, 편성표 정각 알람 제거.
- 개인정보 화면 문구, `APP-OVERVIEW.md`·`RELEASE-CHECKLIST.md`·관련 주석 갱신(§9).

### Out of scope (나중에)
- **백업 확인**: 편성표 시각이 지났는데 푸시가 안 오면 앱이 스스로 치지직을 한 번 확인하는 장치. 푸시 지연(제조사 절전)에 대비하는 2단계 작업이다.
- 편성표 변경을 무음 푸시로 알려 기기 예약을 갱신하는 것, 공지 푸시. 같은 FCM 인프라를 그대로 쓸 수 있다.
- 방송 종료 알림, 방송 제목/카테고리 변경 알림.
- 관리자 웹에 실시간 상태 표시.

## 4. 치지직 API

**공식 Open API**(developers.chzzk.naver.com)에는 채널 하나의 방송 상태를 묻는 엔드포인트가 없다. `GET /open/v1/lives`는 전체 라이브를 시청자 순으로 페이지를 넘겨 가며 돌려줘서, 채널 하나를 찾으려면 목록을 끝까지 훑어야 한다. 1분 주기로 쓰기에는 비싸고 느리다.

**비공식 엔드포인트**(치지직 웹이 실제로 쓰는 것)는 채널 하나를 바로 조회할 수 있다.
- `GET https://api.chzzk.naver.com/polling/v2/channels/{channelId}/live-status` — `content.status`가 `OPEN`/`CLOSE`
- 대안: `GET https://api.chzzk.naver.com/service/v3/channels/{channelId}/live-detail`

**2026-12-09 실측**(미야 채널 `0954dd30ea5bb7e75a551b876f9de917`, 방송 꺼짐): 위 두 엔드포인트는 `content:null`을 돌려준다. 오류 응답과 구분되지 않으므로 상태 판정에 쓸 수 없다. 대신 `GET https://api.chzzk.naver.com/service/v1/channels/{channelId}`의 **`content.openLive`(boolean)**를 기준으로 삼는다. 제목은 켜졌을 때만 `live-status`에서 한 번 더 시도하고, 실패하면 비워 둔다.

결정:
- **비공식 엔드포인트를 쓰되, 조회부를 함수 하나(`fetchLiveStatus(channelId)`)로 격리**한다. 막히거나 형식이 바뀌면 그 함수만 공식 API 순회 방식으로 바꾼다.
- 호출은 **서버 한 곳에서 1분에 1번**이다. 유저 수와 무관하므로 치지직에 주는 부하가 무시할 수준이다.
- 응답이 예상 형식이 아니거나 오류면 **상태를 바꾸지 않는다**(§5.2). 오류를 "꺼짐"으로 읽으면 다음 정상 응답 때 가짜 "켜짐" 알람이 나간다.
- 구현 첫 단계에서 실제 응답을 찍어 필드 이름을 확정한다. 이 문서의 필드명은 공개 라이브러리 기준이다.
- 미야의 `channelId`는 Function 환경 파라미터(`CHZZK_CHANNEL_ID`)로 둔다. 앱은 몰라도 된다.

## 5. 서버 (Cloud Functions)

### 5.1 구성
- `functions/` — TypeScript, Node 22, `firebase-functions` v2 `onSchedule("every 1 minutes")`, 리전 `asia-northeast3`.
- **Blaze 요금제가 필요하다**(예약 실행은 Cloud Scheduler를 쓴다). 월 약 4.3만 회 호출이라 무료 한도(200만 회) 안이고, Scheduler 작업도 계정당 3개까지 무료다.
- `firebase.json`에 `functions` 항목 추가.

### 5.2 상태 문서 `liveStatus/miya`
```
status: "OPEN" | "CLOSE"
liveTitle: string          // 방송 제목 (있으면)
openedAt: Timestamp|null   // 이번 방송이 켜진 시각 (서버 감지 시각)
lastNotifiedAt: Timestamp|null
checkedAt: Timestamp       // 마지막 성공 조회
```
- 규칙: 로그인한 누구나 읽기, 쓰기는 아무도 못 함(Admin SDK는 규칙을 우회).

### 5.3 `pollChzzkLive` 동작
1. `fetchLiveStatus(channelId)`. 실패하거나 형식이 다르면 로그만 남기고 종료한다(문서 그대로).
2. 이전 `status`와 비교:
   - `CLOSE → OPEN`: 방송 시작.
     - **끊김 재연결 방지**: `lastNotifiedAt`이 30분 이내면 알림을 보내지 않고 상태만 갱신한다.
     - **편성표 판정**: `schedules`에서 `startTime`이 [지금 − 60분, 지금 + 30분] 안에 있는 방송을 찾는다. 있으면 `scheduled=true`와 그 편성표 제목을 쓴다.
     - FCM 전송(§5.4) 성공 후 `lastNotifiedAt = now`.
   - `OPEN → CLOSE`: `status`만 갱신(알림 없음).
   - 같으면 `checkedAt`만 갱신.
3. 동시 실행 대비로 상태 읽기/쓰기는 트랜잭션으로 한다.

### 5.4 FCM 메시지
- 대상: 토픽 `miya_live`
- **데이터 전용 메시지**, `android.priority = "high"`, `ttl = 10분`
  - 화면 표시용 `notification` 필드를 넣지 않는다. 앱이 꺼져 있어도 `onMessageReceived`가 불려야 방해금지·유저 설정을 적용할 수 있기 때문이다.
  - TTL을 두는 이유: 기기가 한참 꺼져 있다 켜졌을 때 이미 끝난 방송 알람이 울리면 안 된다.
- payload:
```
type: "live_start"
liveKey: string     // openedAt epoch millis — 중복 수신 판정용
scheduled: "true" | "false"
title: string       // 편성표 제목, 없으면 방송 제목
openedAt: string    // epoch millis
```
- 메시지에 유저 정보는 없다. 모든 구독 기기가 같은 메시지를 받는다.

## 6. 앱

### 6.1 의존성·매니페스트
- `firebase-messaging-ktx` 추가(BOM 33.9.0).
- `<meta-data android:name="firebase_messaging_auto_init_enabled" android:value="false" />` — **앱 설치만으로 토큰이 생기지 않게** 한다(§7).
- `MiyaMessagingService : FirebaseMessagingService` 등록.
- `onNewToken`은 **아무것도 하지 않는다**(서버로 보내지 않음). 토픽 구독은 토큰이 바뀌어도 FCM이 유지한다.

### 6.2 토픽 구독 (`LivePushSubscription`)
- "방송 알림 받기" ON: `FirebaseMessaging.isAutoInitEnabled = true` → `subscribeToTopic("miya_live")`.
- OFF: `unsubscribeFromTopic("miya_live")` → `deleteToken()` → `isAutoInitEnabled = false`.
- 실패(오프라인)하면 원하는 상태를 SharedPreferences에 남기고 앱 시작 시 맞춘다. 화면 스위치는 유저 의도를 따르고, 구독이 실제로 안 됐으면 카드에 작게 "연결 대기 중"을 표시한다.

### 6.3 수신 처리 (`MiyaMessagingService.onMessageReceived`)
1. `type != "live_start"`면 무시.
2. **신선도**: `now - openedAt > 10분`이면 무시.
3. **중복**: 마지막으로 처리한 `liveKey`와 같으면 무시. 처리 후 저장.
4. 설정 읽기: `enabled == false`면 무시(구독 해제가 늦게 반영된 경우).
5. **방해금지**: `DndChecker.isBlocked(LocalDateTime.now(), windows)`면 무시.
6. 울리는 방식:
   - `scheduled == true` → 풀스크린.
   - `scheduled == false` → `guerrillaMode`에 따라 풀스크린 / 일반 알림 / 무시.
7. 풀스크린: 기존 `AlarmReceiver`의 방송 알람 경로를 그대로 탄다. `AlarmService`를 시작하고 `voiceId = settings.voiceId`, `title = "미야 방송 시작: $title"`를 넘긴다. high priority FCM 수신 직후에는 포그라운드 서비스를 시작할 수 있다(Android 12+ 예외).
8. 일반 알림: 채널 `live_start`(중요도 HIGH). 탭하면 치지직 채널을 연다(치지직 앱이 있으면 앱, 없으면 웹). 채널 URL은 `liveStatus`가 아니라 앱 상수로 둔다.

### 6.4 설정 모델 (Room 이관 필요)
`broadcast_settings`에 컬럼 추가:
```
guerrillaMode: String = "NOTIFICATION"   // FULLSCREEN | NOTIFICATION | OFF
```
- 파괴적 마이그레이션을 뺐으므로 **`MiyaDatabase.MIGRATIONS`에 ALTER TABLE 이관을 반드시 추가**한다(`Database.kt` 주석 절차).

### 6.5 편성표 정각 알람 제거
- `BroadcastAlarmScheduler`의 예약 로직을 걷어낸다. 업데이트 직후 **이미 예약돼 있던 정각 알람을 한 번 모두 취소**해야 한다(SharedPreferences `scheduled_broadcast_ids`를 읽어 `cancelExact`한 뒤 비움). 이걸 안 하면 업데이트 후 최대 14일간 정각 알람과 실시간 알람이 이중으로 울린다.
- `BootReceiver`·설정 변경 시의 `sync()` 호출은 "구독 상태 맞추기"로 바꾼다.

### 6.6 UI
- **설정 > 방송 알림**: 기존 on/off·목소리·방해금지에 "편성표에 없는 방송" 선택(풀스크린 / 알림만 / 받지 않기) 추가. 설명 문구는 "방송이 실제로 켜지면 울려요".
- **알람 탭 방송 알림 카드**: "다음 방송까지"는 그대로 둔다(편성표 기준 정보). 문구만 "방송이 켜지면 알려 드려요"로 바꾼다.
- **홈 `LIVE` 배지**: `liveStatus/miya`를 스냅샷 리스너로 구독해 `OPEN`일 때만 "LIVE"를 보여 주고, 아니면 숨기거나 "예정"으로 바꾼다. `checkedAt`이 5분 넘게 갱신되지 않았으면 서버가 멈춘 것이므로 배지를 숨긴다(틀린 LIVE보다 없는 편이 낫다). 홈에서 배지를 누르면 치지직으로 이동한다.

## 7. 개인정보 — 처리방침을 안 써도 되는가

결론부터: **법적으로 "반드시 써야 한다"고 단정하기는 어렵지만 회색지대다. 그래서 앱 안 개인정보 화면을 처리방침의 필수 항목을 갖춘 짧은 방침으로 바꾸는 것을 권장한다.** 비용은 문구 몇 줄이고, 지금 화면의 "수집하지 않음"을 그대로 두는 것은 FCM을 넣는 순간 오해의 소지가 생긴다.

> **결정(2026-12-09)**: 앱 안에 짧은 처리방침을 둔다. 보호책임자 표기는 §30 ① 6호의 "부서의 명칭과 전화번호 등 연락처"를 따라 **"네무리아 미야 운영팀 / nemuriamiya@gmail.com"**으로 한다. 실명과 전화번호는 적지 않는다. 이메일만으로 충분한지는 회색지대이고, 그 위험은 감수하기로 했다. 그 메일함은 실제로 확인한다(열람·삭제 요청 응답 기한 10일).

### 7.1 "안 써도 된다"는 쪽의 근거
- 처리방침 의무(개인정보 보호법 §30)는 **개인정보처리자**에게 걸린다. 처리자는 "업무를 목적으로 개인정보파일을 운용하기 위해" 개인정보를 처리하는 자다(§2 5호).
- 토픽 방식에서는 **토큰이 우리 서버로 한 번도 오지 않는다.** 우리는 토큰 목록(개인정보파일)을 갖고 있지 않고, 볼 수도 없다.
- FCM 토큰은 설치본에 묶인 난수다. 우리가 가진 정보 중 이것과 결합해 사람을 알아볼 수 있는 것이 없다(§2 1호 나목의 "쉽게 결합"). 이미 쓰고 있는 익명 uid와 같은 성격이고, 기존 판단(익명 uid는 개인정보가 아니다)과도 일관된다.
- 개인 배포(APK)라 Play 스토어의 방침 요구도 받지 않는다.

### 7.2 "써야 한다"는 쪽의 근거
- **FCM 토큰이 개인정보인지에 대한 공식 해석(개인정보위 결정 등)이 없다.** 확정된 답이 없다.
- 보수적으로 보면 기기 식별자는 "온라인 식별자"이고, 우리 앱에 넣은 SDK가 그것을 구글로 보낸다. §2 5호는 "스스로 또는 **다른 사람을 통하여**" 처리하는 자도 처리자로 본다. 이렇게 읽으면 구글은 수탁자가 되고, 우리에게는 처리방침(§30)과 위탁 공개(§26), 국외 이전 고지(§28의8)가 따라온다.
- **실무 관행**은 이 보수적 해석을 따른다. 공개된 국내 앱 처리방침 다수가 FCM 토큰을 수집 항목에 적고, Google LLC를 푸시 발송 수탁자 겸 국외 이전 대상으로 밝힌다.
- 지금 앱과 문서는 "푸시 토큰을 더하면 전제가 깨진다"고 스스로 적어 두었다(`InfoSettingsScreen`, `RELEASE-CHECKLIST.md` §3). 그 기준을 바꾸려면 근거를 남겨야 한다.

### 7.3 권장안
1. **설계 조건으로 위험을 최소화한다**(이 문서에 이미 반영):
   - 토큰을 우리 서버에 저장하거나 전송하지 않는다(`onNewToken`은 비워 둔다).
   - 옵트인: 자동 초기화를 끄고, "방송 알림 받기"를 켤 때만 토큰을 만든다. 끄면 `deleteToken()`으로 지운다.
   - 메시지에 유저별 정보가 없다(토픽 전원 동일).
2. **앱 안 개인정보 화면을 짧은 처리방침으로 바꾼다.** 제목은 "개인정보 처리 안내"로 하고 아래 항목을 담는다.
   - 처리하는 정보: 익명 세션 id(Firebase Auth), 방송 알림을 켠 경우 기기의 푸시 토큰(Firebase Cloud Messaging)
   - 목적: 콘텐츠 접근 확인, 방송 시작 알림 전송
   - 보관: 우리 서버에는 저장하지 않음. 토큰은 Google이 FCM 운영을 위해 보관하며, 방송 알림을 끄면 삭제됨
   - 위탁·국외 이전: Google LLC(미국 등), 위 목적, 알림을 켤 때 전송, 알림을 끄면 중단
   - 거부 방법과 불이익: 방송 알림을 끄면 됨. 이 경우 방송 시작 알림만 받지 못함
   - 문의처: **`SettingsLinks.SUPPORT_EMAIL`이 지금 비어 있다.** 처리방침에는 연락처가 필요하므로 이번 작업에서 채워야 한다.
3. 설정 > 정보의 "개인정보 · 수집하지 않음"은 "개인정보 · 저장하지 않음"으로 바꾼다. 우리 서버에는 아무것도 남지 않는다는 사실은 그대로 참이다.
4. Play에 올리게 되면 그때는 수집 여부와 상관없이 웹 URL로 된 방침이 필요하다. 위 화면 내용을 그대로 옮기면 된다.

> 이 판단은 법률 자문이 아니다. 정식 배포 전에 문구를 한 번 확인받는 것을 권한다.

### 7.4 광고성 정보 (정보통신망법 §50)
- 방송 시작 알림은 유저가 직접 켠 **서비스 알림**이라 광고성 정보가 아니다.
- **같은 토픽이나 앞으로 만들 공지 푸시로 굿즈·후원·유료 상품을 홍보하면 광고성 정보가 된다.** 그때는 별도 사전 동의, 제목 앞 "(광고)" 표기, 수신 거부 방법 안내, 야간(21시~08시) 별도 동의가 필요하다. 방송 알림 토픽으로는 홍보를 보내지 않는다는 원칙을 정해 둔다.

## 8. 실패 모드

| 상황 | 결과 | 대응 |
|---|---|---|
| 치지직 API 변경·차단 | 감지 중단, 알림 없음 | `checkedAt`이 멈춘다 → 홈 배지가 숨는다. Function 오류 로그 알림(Cloud Monitoring)을 건다. 조회부만 교체한다(§4) |
| Function 장애 | 위와 같음 | 같음 |
| 제조사 절전으로 푸시 지연 | 늦게 울리거나 TTL이 지나 안 울림 | 10분 신선도 판정. 근본 대책은 2단계 백업 확인 |
| 방송 잠깐 끊김 후 재개 | — | 30분 재알림 방지 |
| 업데이트 직후 이중 알람 | — | 기존 정각 예약 일괄 취소(§6.5) |
| 오프라인에서 알림 ON | 구독 안 됨 | 원하는 상태를 저장하고 다음 실행 때 맞춤. "연결 대기 중" 표시 |

## 9. 같이 고칠 문서·주석

- `APP-OVERVIEW.md`: §1-4(방송 알림 정의), §2.2(LIVE 배지), §2.1의 "푸시 토큰" 문장, 알려진 한계 목록의 LIVE 항목, Cloud Functions가 다시 있다는 사실.
- `RELEASE-CHECKLIST.md`: §1-2(방침 불필요 근거), §1-3의 "Functions를 내린다"(이번엔 다시 배포한다는 점), §3 데이터 표(서버로 나가는 것에 FCM 토큰 추가, 위치는 Google), "전제가 깨지는 순간"의 FCM 항목을 "토큰을 우리 서버에 저장하면"으로 좁힌다. Blaze 전환과 `CHZZK_CHANNEL_ID` 설정, Functions 배포 순서를 추가한다.
- `InfoSettingsScreen.kt`, `SettingsLinks.kt`, `AuthRepository` 주석.

## 10. 검증

- **Function**: 로컬 에뮬레이터에서 `fetchLiveStatus`를 가짜로 바꿔 끼우고 상태 전이를 확인한다(CLOSE→OPEN 알림 1회 / 30분 내 재OPEN 무시 / 오류 시 상태 유지 / 편성표 창 판정). 실제 채널로 응답 필드를 한 번 확인한다.
- **앱 컴파일 게이트**: `./gradlew :app:compileDebugKotlin`, 최종 `./gradlew :app:assembleDebug`.
- **수동 시나리오**(Firebase 콘솔 또는 `scripts/`의 테스트 전송 스크립트로 토픽에 메시지 발송):
  1. 알림 ON → `scheduled=true` 메시지 → 풀스크린 음성 알람.
  2. `scheduled=false` + 게릴라 "알림만" → 일반 알림, 탭하면 치지직으로 이동.
  3. 방해금지 시간대 → 아무것도 안 울림.
  4. 같은 `liveKey` 두 번 → 한 번만 울림. `openedAt`이 15분 전 → 안 울림.
  5. 알림 OFF → 이후 메시지를 받지 않음(토큰 삭제 확인).
  6. 앱 종료 상태·잠금화면·도즈에서 1번 재현.
  7. 업데이트 설치 후 기존 정각 알람이 울리지 않음.
  8. 홈 배지: `liveStatus` 문서를 OPEN/CLOSE로 바꿔 즉시 반영, `checkedAt`이 오래되면 숨김.
     **주의**: 문서를 손으로 바꾸는 것은 미야가 방송하지 않을 때 `OPEN`으로 바꾸는 것만 한다. 다음 조회(1분 안)가 CLOSE로 되돌리며 알림은 나가지 않는다. **방송 중에 `CLOSE`로 바꾸면 다음 조회가 꺼짐→켜짐으로 보고 구독자 전원에게 알림을 보낸다.** `status`에 OPEN/CLOSE가 아닌 값(오타 등)을 넣으면 서버는 첫 조회처럼 다뤄 알리지 않고 상태만 다시 쓴다.
