# Miya (미야) 앱 총정리

> 2026-08-26 기준(방송 알림·개인정보 부분은 2026-12-09 갱신). 이 문서 하나로 앱의 컨셉·화면·기능·기술 제약을 파악하고 작업을 시작할 수 있도록 작성됨.

---

## 1. 이 앱이 뭔가

**버튜버 '미야(Miya)' 단 한 명을 위한 팬 전용 알람 앱.**

핵심 루프:

1. **미야가 목소리와 영상을 직접 올린다** (운영자가 관리자 웹으로 업로드 — TTS 아님, 실제 녹음).
2. **유저는 그걸 알람으로 쓴다** (잠금화면 위 풀스크린 기상 알람).
3. **목소리는 "테마"에 묶여 있고, 올라오는 즉시 모두에게 열린다.** 받기·개방 단계가 없다. 목소리는 **현재 적용 중인 테마와 무관하게** 알람에 쓸 수 있다.
4. **미야가 치지직에서 실제로 방송을 켜면**, 방송 알림을 켜 둔 유저에게 알림이 간다. 편성표에 있던 방송이면 **미야 목소리 풀스크린 알람**, 편성표에 없는 방송(게릴라)이면 유저가 고른 방식(풀스크린 / 일반 알림(기본) / 끔)으로 울린다. 요일별 **방해금지 시간**에는 울리지 않는다.
   - 편성표 정각에 울리던 예약 알람은 걷어냈다(2026-12-09). 방송이 늦게 켜지거나 취소돼도 정각에 울려 버렸기 때문이다. 업데이트한 앱은 업데이트 직후(`MY_PACKAGE_REPLACED`)와 앱을 켤 때마다 `BroadcastAlarmScheduler.sync()`가 돌아 남은 예약을 한 번 지우고, 방송 알림을 켜 둔 유저는 토픽 구독도 맞춘다. 오프라인이라 구독이 실패해도 다음 앱 시작 때 다시 맞춘다.
   - 감지는 서버가 한다. Cloud Function `pollChzzkLive`(asia-northeast3)가 1분마다 치지직 채널 API의 `openLive`를 보고, 꺼짐→켜짐으로 바뀌면 FCM 토픽 `miya_live`에 데이터 메시지를 보낸다(높은 우선순위, TTL 10분). 같은 방송이 잠깐 끊겼다 다시 켜지면 30분 안에는 다시 보내지 않는다.
   - 앱은 받은 메시지를 기기 안에서 판정한다 — 10분이 지났거나 이미 받은 방송이면 버리고, 알림이 꺼져 있거나 방해금지 시간이면 울리지 않는다. 알람 서비스를 띄우지 못하면 일반 알림으로 대신한다.

돈/코인/구매 개념 없음. 다중 스트리머/팔로우 개념 없음(미야 단일).

### 테마의 두 종류

| 종류 (`kind`) | 하는 일 |
|---|---|
| `skin` | 앱 외형(메인 이미지·강조색·폰트)을 바꾸는 비주얼 테마. "적용"할 수 있다. |
| `voicePack` | 목소리 묶음일 뿐. **적용할 수 없다.** 생일·기념일처럼 비주얼을 준비할 이유가 없는 이벤트 대사용. 표지 이미지는 선택. |

작업 중인 테마는 관리자 웹에서 **공개 상태 → 작업 중**(`draft: true`)으로 두면 앱 갤러리에서 빠진다. **서버가 가리는 것이 아니라 앱이 거르는 것이다**(§3) — 아직 보여 줄 때가 아닌 것에만 쓴다.

> 코드로만 열리는 한정 테마가 있었다(2026-07-25 ~ 2026-12-02). 익명 세션에서는 재설치·기기 변경 때 개방 기록이 사라져 "한 번 열면 영구히"라는 약속을 지킬 수 없었고, 그 하나를 위해 서버 은폐 3층·Cloud Functions·Storage 조회 한도 곡예를 지고 있었다. 배포 전에 걷어냈다.

---

## 2. 화면 구성

내비게이션: Navigation Compose 미사용. `MainActivity`가 문자열 상태(`currentScreen`)로 화면을 직접 전환한다. 하단에 **플로팅 바텀 바** 5탭 — 홈 / 알람 / 테마 / 스케줄 / 설정 (`ui/components/BottomBar.kt`).

### 2.1 로그인은 없다 (`ui/auth/SignInGate.kt`)

**계정이 없다.** 회원가입도, 로그인 화면도, 아이디도 비밀번호도 없다. 앱을 켜면 바로 홈이다.

그런데도 세션은 있다. 보안 규칙이 모든 읽기에 `request.auth`를 요구하기 때문이다(§3) — 빼면 테마 이미지와 목소리·영상 파일이 인터넷에 열린다. 그래서 **사람을 알아보지 않는 익명 세션**을 쓴다 — `AuthRepository.ensureSignedIn()`이 세션이 없을 때만 `signInAnonymously()`를 부른다.

- `SignInGate`는 로그인 화면이 아니다. 첫 실행에 세션을 만드는 동안만 덮고, 유저가 할 일은 없다. 두 번째 실행부터는 저장된 세션이 즉시 돌아와 아예 뜨지 않는다. 첫 실행에 네트워크가 없을 때 "왜 비었는지" 말하고 다시 시도할 길을 주는 것이 이 화면의 존재 이유다.
- **Firebase 콘솔에서 익명 인증 공급자를 켜야 동작한다.** 꺼져 있으면 `signInAnonymously()`가 거부되고 앱이 게이트에서 멈춘다.
- uid는 설치본에 묶인 난수이고 **서버의 어떤 데이터에도 붙지 않는다.** 유저별 기록(`users` 컬렉션)이 없으므로 앱을 지우거나 기기를 바꿔도 서버 쪽에서 잃는 것이 없다 — 새 설치본은 새 세션으로 같은 테마를 전부 본다. (알람과 받아 둔 파일은 기기 안에만 있으므로 그것은 사라진다.)
- 지금은 **우리 서버에 개인정보를 저장하지 않는다.** 이메일·이름·사진을 받지 않고 Analytics도 쓰지 않으므로 그 uid에 결합할 식별정보가 서버에 없다.
- 다만 이것은 지금 기능이 그렇다는 것이지 지켜야 할 선이 아니다(2026-12-09 정정). 처음에 지키려던 것은 **운영자(미야)의 실명과 전화번호를 처리방침에 드러내지 않는 것**이었고, 그것은 처리방침을 "네무리아 미야 운영팀 · nemuriamiya@gmail.com" 이름으로 내는 것으로 해결했다 — 보호책임자 자리에는 담당 부서 이름과 연락처를 적어도 된다(개인정보 보호법 §30, 시행령). 그래서 치지직 로그인·출석처럼 **사람별 기록이 필요한 기능은 더할 수 있다.** 더할 때 따라오는 일은 아래와 `docs/RELEASE-CHECKLIST.md` §3 "식별정보를 저장하게 되면"에 적었다.
- 방송 알림을 켜면 FCM 푸시 토큰이 생긴다. 토큰은 토픽 구독에만 쓰이고 **우리 서버로 오지 않는다**(`onNewToken`은 비어 있다). 자동 초기화를 꺼 두어 알림을 켤 때만 토큰을 만들고, 끄면 구독 해제와 함께 `deleteToken()`으로 지운다. 다만 토큰과 FCM SDK가 붙이는 기기 정보는 Google로 가므로, 설정 > 정보 > **개인정보 처리 안내**를 짧은 처리방침으로 바꿨다(처리 항목·위탁·국외 이전·보호책임자). 판단 근거는 `docs/superpowers/specs/2026-12-09-chzzk-live-alarm-design.md` §7.
- **식별정보를 우리 서버에 저장하는 기능**(치지직 로그인, 출석 기록, 사연 보내기, 문의 폼, 토큰 등록)이나 정보를 새로 내보내는 SDK(크래시 리포팅)를 더하면, 앱 안의 짧은 안내를 **제대로 된 처리방침**으로 키우고 지울 길(탈퇴·삭제)을 함께 만들어야 한다. 막는 이유가 아니라 같이 해야 할 일이다. 자세한 사정은 `docs/RELEASE-CHECKLIST.md` §3과 `ui/settings/SettingsLinks.kt` 주석에 적어 뒀다.

### 2.2 홈 (`ui/home/HomeScreen.kt`)

- 상단: 현재 적용 테마의 미야 메인 이미지.
- **"미야와 함께한 N일째"** D-Day (Firestore `ddays` 실연동, 관리자 웹에서 관리).
- **다음 방송 예정** 카드 — 날짜·시간·제목, 없으면 "예정된 방송이 없어요". 우측에 방송 알림 on/off 버튼.
- 카드의 **`LIVE` 배지는 실제 방송 상태를 따른다**(Firestore `liveStatus/miya`). 서버가 5분 넘게 확인하지 못했으면(`checkedAt`) 모르는 것으로 보고 숨긴다. 방송 중일 때 카드를 누르면 치지직 방송 페이지(`https://chzzk.naver.com/live/0954dd30ea5bb7e75a551b876f9de917`)가 열린다.
- 편성표 진입.

### 2.3 테마 갤러리 (`ui/shop/ShopScreen.kt`, 라우트명 `gallery`, 탭 라벨 "테마")

- 헤더 "테마".
- **필터 칩** `전체 / 테마 / 보이스팩` + 검색창 + 3열 그리드.
- 카드: 표지가 없으면 그 테마의 강조색과 ♪ 아이콘으로 코드가 직접 그린다. 보이스팩에는 "보이스" 배지.
- 카드 탭 → **모달 바텀시트**: 아바타·이름 + 상태 버튼 + 목소리 목록.
  - 적용 중 → "적용 중" / 그 외 → "적용". 받기 단계는 없다.
  - **보이스팩은 적용 버튼이 없다.** 대신 "알람에서 선택할 수 있습니다"와 목소리 개수를 보여준다.
  - 목소리 행마다 **미리듣기(▶)** 와 **"알람"** 버튼. 알람 버튼은 그 목소리가 지정된 새 알람 편집 화면으로 바로 넘긴다.

### 2.4 알람 (`ui/alarm/`)

- **방송 알림** 카드 (on/off, "다음 방송까지"), **방해 금지 시간 설정** 진입.
- **내 알람** 목록 + 검색 + "알람 추가".
- 편집 화면: 시간 다이얼, 이름, 반복 요일, 날짜, **목소리 선택** 또는 **영상 선택**(둘 중 하나만).
- 목소리 고르기 화면은 테마별로 묶은 목록 하나다. (예전엔 "보유한 음성 / 테마별 보기" 두 탭이 있었는데, 개방이 없어지면서 두 탭의 내용이 같아져 합쳤다.)
- 영상은 **고르는 시점에 받아 암호화해 둔다.** 울릴 때 받게 두면 네트워크가 없을 때 알람이 실패한다. 상한은 30초·20MB.
- 알람 편집 중에는 바텀 바 숨김.

### 2.5 주간 편성표 (`ui/schedule/ScheduleScreen.kt`)

- 주간 캘린더 + 이전/다음 주·달 이동, "다가오는 일정", 휴방 표시.

### 2.6 공지 (`ui/notice/NoticeScreen.kt`)

- 미야가 어드민에서 올린 공지 목록. 고정(`pinned`)이 위로 온다. 홈 카드에서 들어간다.

### 2.7 설정 (`ui/settings/SettingsHost.kt`, 라우트명 `profile`, 탭 라벨 "설정")

`SettingsHost`가 스택으로 하위 화면을 오간다(`NavHost`가 아니라 `mutableStateListOf`).

| 하위 화면 | 내용 |
|---|---|
| 알람 | 스누즈(간격·횟수), 볼륨, 진동, 자동 종료, 기본 목소리 |
| 방송 알림 | 알림 on/off(꺼 두면 FCM 토큰이 없다, 오프라인이면 "연결 대기 중"), 편성표에 없는 방송(풀스크린 / 일반 알림 / 끔), 알림 목소리, **방해금지 시간**(월~일 7행) |
| 권한 | 알림·정확한 알람·전체 화면 알림·배터리 최적화 |
| 저장 공간 | 목소리·영상 용량, **영상 보관 한도**, 삭제 |
| 화면 | 다크모드, 적용 테마 |
| 정보 | 버전, **개인정보 처리 안내**(짧은 처리방침 — 서버에 저장하지 않는다는 것과 FCM 토큰이 Google로 가는 사정), 라이선스, 문의(주소는 `SettingsLinks.kt`) |

### 2.8 알람 발동 화면 (`ui/alarm/AlarmActivity.kt`) — 별도 Activity

- 잠금화면 위 풀스크린. 목소리 알람이면 서비스가 반복 재생 + 진동, 영상 알람이면 **화면이** 영상과 소리를 함께 낸다(`AlarmVideoPlayer`) — 둘을 나눠 재생하면 입모양이 어긋나기 때문이다.
- 뒤로가기로 끌 수 없다.
- `singleInstance`다. 다음 알람은 새 인스턴스가 아니라 `onNewIntent`로 들어오므로, 화면이 보는 값은 인텐트가 아니라 `AlarmArgs` 상태다.
- 알람을 멈추는 길은 이 화면의 버튼만이 아니다(알림의 끄기, 자동 종료, 미루기). 그래서 `AlarmSession`이 "울리는 중"을 들고 있고, **서비스가 끄면 화면도 스스로 닫힌다.**
- 영상 알람도 설정의 알람 볼륨을 따른다(`AppSettings.volumeScale`).

### 기타

- **온보딩 코치마크** (`ui/onboarding/`): 첫 실행에 홈→알람으로 3단계 말풍선 투어.
- **알람 권한 게이트** (`ui/permission/AlarmPermissionGate.kt`): 안내가 아니라 **차단**이다. 권한이 없으면 앱을 쓸 수 없다.

---

## 3. 서버 규칙: 세션이 있으면 전부 열린다

| 대상 | 읽기 | 쓰기 |
|---|---|---|
| `themes` / `voices` / `videos` (Firestore) | 로그인한 누구나. 목록 조회도 좁힐 필요 없다. | 관리자 |
| 테마 이미지·목소리·영상 파일 (Storage) | 로그인한 누구나 | 관리자 |
| `schedules` / `ddays` / `notices` | 누구나(비인증 포함) | 관리자 |
| `liveStatus/miya` | 로그인한 누구나 | **아무도 못 함**(Cloud Function이 admin SDK로 쓴다) |
| 규칙에 적지 않은 컬렉션·경로 | **아무도 못 함** | 아무도 못 함 |

판정은 "로그인했는가" 하나다. 유저마다 다른 테마를 내보내지 않으므로 규칙이 다른 문서를 짚을 일이 없고, Storage 규칙이 Firestore를 한 번도 조회하지 않는다.

### 알아 둘 것

- **`draft`는 서버가 가리지 않는다.** 앱(`AccessibleThemes`)과 기본 테마 계산(`ThemeManager`)이 걸러낼 뿐, Firestore를 직접 짚는 사람에게는 보인다. 규칙 테스트가 이 사실을 못박아 두었다(`tests/rules.test.mjs` 4번).
- 익명 세션은 사람을 알아보는 장치가 아니라 **"앱을 거쳐 왔는가"를 묻는 문턱**이다. API 키가 APK에 실려 나가므로 작정한 사람은 세션을 만들 수 있다. 유출된 파일 URL이 영구히 사는 것을 막는 것이 목적이고, 그 이상은 아니다.
- 걷어낸 한정 테마 계층(`codes`·`rateLimits`·`users`·`unlocks`)은 규칙에서 빠져 **관리자도 못 읽는다.** 남은 옛 문서가 있으면 콘솔이나 admin SDK로 지운다.

---

## 4. 디자인 시스템

### 4.1 테마가 정하는 것은 강조색 두 개뿐

Firestore `themes/{id}`에서 내려오는 것은 **`primaryLight`(라이트 모드용)와 `primaryDark`(다크 모드용)** 뿐이다. 나머지 색은 `buildMiyaColors`가 조립한다. 유저가 테마를 적용하면 앱 전체 색이 부드럽게 바뀐다.

### 4.2 색상 롤 — `MiyaTheme.colors.*`로만 접근

| 롤 | 용도 |
|---|---|
| `background` | 화면 바탕 |
| `surface` | 카드 바탕 |
| `surfaceMuted` | 입력필드·선택칩·구분선 바탕 |
| `ink` | 본문 글자 |
| `inkMuted` | 보조 글자 |
| `primary` | 브랜드 강조색 (테마가 정하는 유일한 값) |
| `secondary` | 약한 강조 — primary에서 파생 |
| `onPrimary` | primary 위에 얹는 글자·아이콘 — primary에서 파생 |

**임의 색상 하드코딩 금지.** (예외: 이미지 위 가독성용 `Color.Black/White` 오버레이)

### 4.3 폰트 (`res/font/`) — 하나로 통일돼 있다

**앱 전체가 `GhanaTypography` 하나를 쓴다**(`ui/theme/Theme.kt`). 테마 문서의 `fontType`은
Firestore → `ThemeManager` → `MiyaTheme`까지 그대로 흐르지만 **읽고 쓰지 않는다** — 테마마다
글꼴이 갈리면 같은 앱인데 화면마다 인상이 달라지기 때문이다.

되돌리려면 `Theme.kt`의 `val typography = GhanaTypography` 한 줄을 `fontType` 분기로 바꾸면
된다. 배선은 그대로 살아 있다.

| 패밀리 | 파일 | 상태 |
|---|---|---|
| Ghana Chocolate | `ghana_chocolate.ttf` | **현재 전 화면이 이것을 쓴다** |
| Heir of Light (regular/bold) | `heir_of_light_*.ttf` | `HeirTypography`로 정의만 돼 있음 |
| Pretendard Variable | `pretendard_variable.ttf` | `PretendardTypography`로 정의만 돼 있음 |

### 4.4 공용 컴포넌트 (`ui/components/`)

`SoftComponents.kt`(SoftCard·SoftBadge·SoftPillButton — 현재 화면 대부분이 쓴다), `GothicComponents.kt`, `BottomBar.kt`, `GradientDivider.kt`, `TopBar.kt`

---

## 5. 기술 스택 & 제약

- **UI**: Jetpack Compose + Material 3 (100% Compose)
- **아키텍처**: MVVM + Clean Architecture, Hilt DI, Coroutines/Flow
- **백엔드**: Firebase — Auth(익명), Firestore, Storage, Cloud Messaging(토픽). **Cloud Functions가 다시 있다**(`functions/`) — 방송 감지용 `pollChzzkLive` 하나다. 그래서 프로젝트가 **Blaze 요금제**여야 한다. (한정 테마 시절의 `redeemCode`·`deleteAccount`와는 무관하다.)
- **로컬**: Room **v15**(`alarms`, `stream_schedules`, `app_settings`, `broadcast_settings`(v15에 게릴라 방송 방식 `guerrillaMode` 추가), `dnd_windows`, `ddays`), SharedPreferences.
  유저 알람은 서버에 사본이 없다 — 파괴적 폴백을 쓰지 않고 스키마를 `app/schemas/`에 커밋하며, 버전을 올릴 때마다 `MiyaDatabase.MIGRATIONS`에 이관을 적고 기기에서 확인한다. (`ddays` 테이블은 쓰이지 않는 잔재다. D-Day는 Firestore에서 읽는다.)
- **알람**: AlarmManager `setAlarmClock` → BroadcastReceiver → Foreground Service
- **보안**: 목소리·영상 파일은 AES-256/GCM으로 기기에 암호화 저장(키는 Android Keystore), 재생 시 메모리에서만 복호화. 평문 파일을 디스크에 만들지 않는다. 루팅 기기는 시스템 알람음 폴백. 영상 상한 30초 / 20MB.
- **받다 만 파일**: 암호화 결과는 임시 파일에 쓰고 다 쓴 것만 제자리로 옮긴다(`util/AtomicFileWrite.kt`). 복호화가 실패하는 파일은 지워서 다음에 다시 받게 한다 — 남겨 두면 앱이 받아 둔 것으로 보고 영영 기본 알람음으로 울린다.
- **영상 보관 한도**: 유저가 정한 한도를 넘으면 오래 안 쓴 것부터 지운다(`domain/model/VideoStorageBudget.kt`). 알람이 쓰는 영상은 절대 지우지 않는다.
- Min SDK 26 / Target 36 / Compile 36. 이미지 로딩 Coil.
- 실행하려면 `app/google-services.json` 필요(저장소엔 없음).
- 관리자 웹 빌드에는 `admin/.env` 필요(`admin/.env.example` 복사 후 `firebase apps:sdkconfig WEB` 값으로 채운다). 없으면 **빌드가 실패한다** — `vite.config.ts`가 막는다. 흰 화면을 배포한 뒤 알아채는 것보다 낫기 때문이다.

### 검증 수단

| 대상 | 명령 |
|---|---|
| 앱 단위 테스트 (22개 파일 · 131개) | `./gradlew :app:testDebugUnitTest` |
| 앱 정적 검사 (오류 0) | `./gradlew :app:lintRelease` |
| 앱 빌드 | `./gradlew :app:assembleDebug` |
| DB 이관 (기기 필요) | `./gradlew :app:connectedDebugAndroidTest` |
| 보안 규칙 (34개 — Firestore 21 + Storage 13, 에뮬레이터) | `cd tests && npm test` — Java 필요, `tests/README.md` 참고 |
| 관리자 웹 접근 경로 (4개) | `tests/admin-access.test.mjs` — **기본 `npm test`에 들어 있지 않다.** 파일을 지정해 따로 돌린다 |
| 관리자 웹 (테스트 114개) | `cd admin && npm run build && npm test && npm run lint` |

계측 테스트(androidTest)는 둘이다 — 프로젝트 생성 시 딸려온 `ExampleInstrumentedTest` 스텁과
`MiyaDatabaseMigrationTest`(스키마 12→13 이관에서 알람이 살아남는지 본다).

**알람은 유닛 테스트로 잡히지 않는다.** AlarmManager·포그라운드 서비스·재부팅이 얽혀 있어
기기에서만 확인된다 — 알람을 건드렸다면 `docs/DEVICE-QA.md`의 절차(T1~T18)를 돌려야 한다.

---

## 6. 데이터 구조 (Firestore)

```
themes/{themeId}    name, mainImage, fontType, primaryLight, primaryDark,
                    isDefault, order,
                    kind: "skin"|"voicePack",
                    draft: true                ← 있으면 앱 갤러리에서 빠진다(서버는 안 가린다)
voices/{voiceId}    themeId, name, audioUrl
videos/{videoId}    themeId, name, videoUrl, durationSec,
                    focusX, focusY             ← 잘라 채울 때 가운데에 둘 지점(0~1)
schedules/{id}      date("2026-07-25"), startTime("20:00", 없으면 시간 미정),
                    title, description, category
ddays/{id}          title, date, emoji, mainImage, repeatsYearly, baseYear, order
notices/{id}        title, body, mainImage, pinned      ← 공지 화면·홈 카드
admins/{uid}        문서가 있으면 관리자
liveStatus/miya     status("OPEN"|"CLOSE"), liveTitle, openedAt, checkedAt, lastNotifiedAt
                                               ← Cloud Function만 쓴다. 홈 LIVE 배지가 읽는다
```

**유저별 문서가 없다.** 방송 알림을 켠 유저 목록도 우리에게 없다 — 구독자 관리는 FCM 토픽이 한다. 적용 중인 테마도 기기의 SharedPreferences에만 있다. 예전엔 `users/{uid}.appliedThemeId`에 사본을 뒀지만, 익명 세션이라 다른 기기에서 읽힐 수 없어 쓰기만 하고 읽히지 않는 값이었다.

**기본 테마는 문서 ID가 아니라 `isDefault: true`로 찾는다.** 관리자 웹으로 만든 테마는 자동 생성 ID를 가지므로 ID를 코드에 박으면 안 된다(실제로 그 불일치로 신규 유저 홈이 비어 있었다). 표시가 없으면 `order`가 가장 앞선 테마를 쓴다.

시드: `scripts/seed-firestore.mjs`

---

## 7. 파일 맵

```
app/src/main/java/com/nemuria/miya/
├── MainActivity.kt              # 화면 전환 + 바텀바 + 권한 게이트
├── ui/theme/                    # MiyaColors, Theme(MiyaTheme), Type, ThemeManager
├── ui/components/               # SoftComponents, GothicComponents, BottomBar ...
├── ui/auth/ home/ shop/ alarm/ schedule/ notice/ settings/ onboarding/ permission/
├── service/                     # AlarmService(포그라운드), VideoPlaybackWatchdog, AlarmSession
├── receiver/                    # AlarmReceiver, BootReceiver
├── data/repository/
│   ├── AccessibleThemes.kt      # 갤러리 테마 목록 (draft를 거른다)
│   ├── FirebaseSession.kt       # 세션이 생긴 뒤에 Firestore 리스너를 연다 (첫 실행 경쟁 방지)
│   └── ThemeDocMapping.kt       # 문서→도메인 순수 변환 (테스트 대상)
functions/                       # Cloud Functions — pollChzzkLive (치지직 방송 감지 → FCM 토픽)
admin/                           # 관리자 웹 (React + Vite, Firebase Hosting)
tests/                           # Firestore·Storage 보안 규칙 테스트
scripts/                         # 시드·정규화 스크립트
docs/superpowers/specs|plans/    # 설계 문서·구현 플랜
```

비즈니스 로직(건드리지 말 것): `domain/`, `data/`, `di/`, `util/`, `receiver/`, `service/`

**디자인 작업의 안전 경계**: ViewModel의 public API(uiState 필드, 콜백 시그니처)를 유지하면 화면 Composable 내부는 자유롭게 갈아엎어도 된다.

**관리자 웹(`admin/`) 탭**: 테마 · 목소리 / 방송 스케줄 / 스케줄표 이미지 / D-Day / 공지. **스케줄표 이미지**(`/schedule-image`, `admin/src/schedule-image/`)는 `schedules` 컬렉션을 읽어 주간 편성표 PNG를 만들어 로컬로 내려받기만 한다 — Firestore에도 Storage에도 아무것도 쓰지 않는다. 카드 문구는 화면에서 고칠 수 있지만 그 수정은 이미지에만 반영되고, 실제 일정 데이터는 바뀌지 않는다.

배경·카드 PNG(`admin/src/schedule-image/assets/*.png`, `positions.json`)는 **생성물이다.** PSD에서 `scripts/extract-schedule-assets.mjs`로 뽑아낸 것이라 손으로 고치면 안 된다. 디자인이 바뀌면 PSD를 고친 뒤 스크립트를 다시 돌려서 에셋을 갱신한다(사용법은 `scripts/README.md`). 폰트(`assets/fonts/*.otf`, `*.ttf`)는 woff2로 바꾸지 않고 원본을 그대로 커밋해 뒀다 — 산돌 어그로체 라이선스가 임베딩은 허용해도 폰트 파일 자체의 수정은 금지하기 때문이다.

---

## 8. 알려진 상태 / 미완성

- **방송 알림은 서버 하나에 기대고 있다.** 치지직 API가 바뀌거나 막히면 감지가 멈춘다 — `checkedAt`이 멈춰 홈 LIVE 배지가 숨는 것으로 드러나고, Cloud Monitoring의 `pollChzzkLive` 오류 알림으로 알아챈다. 제조사 절전으로 푸시가 10분 넘게 늦으면 울리지 않는다(앱 쪽 백업 확인은 아직 없다).
- **방송 알림과 LIVE 배지는 폰 시계에 기댄다.** 앱은 메시지의 `openedAt`(서버 시각)을 폰 시각과 비교해 10분이 지났으면 버린다. 그래서 **폰 시계가 10분 넘게 빠르면 방송 알림이 하나도 울리지 않는다.** 홈 배지도 `checkedAt`을 폰 시각과 비교하므로 **폰 시계가 5분 넘게 빠르면 방송 중에도 LIVE 배지가 숨는다.** 자동 시간 설정을 끈 기기에서만 생긴다.
- **아무것도 보이지 않은 고우선순위 메시지는 FCM이 우선순위를 낮출 수 있다.** 서버는 data-only 메시지를 high priority로 보내는데, 방해금지 시간대·게릴라 알림 끔·오래된 메시지처럼 앱이 받고도 아무것도 띄우지 않는 경우가 쌓이면 Android가 이 앱의 high priority 메시지를 normal로 낮춰 도즈 중 전달이 늦어질 수 있다. 풀스크린을 띄우지 못하면 일반 알림으로 대신하는 것(`startOrFallback`)이 지금 기대는 유일한 대비다.
- **Storage 파일은 로그인한 요청에만 열린다**(2026-08-02, 판정 단순화 2026-12-02). 앱은 목소리·영상을 Storage SDK로 받고, 이미지는 Coil 인터셉터가 `Authorization` 헤더를 붙인다. **남은 일: `scripts/revoke-storage-tokens.mjs`를 아직 돌리지 않았다면 예전 `?token=` URL이 살아 있어 규칙이 무력하다** — 배포 순서는 `scripts/README.md` 참고.
- **어드민은 브라우저에서 직접 봐야 한다.** 토큰을 없앤 뒤로 어드민은 SDK(`getBlob`)로 파일을 받는데 그건 XHR이라 **버킷에 CORS 설정이 있어야 한다**(`cors.json`, 2026-08-24 최초 적용). 규칙 테스트와 앱으로만 검증하면 어드민에서 이미지가 안 뜨는 것을 놓친다.
- 이미 공개한 보이스팩을 잠시 내리려면 `draft`로 돌리면 된다. 갤러리와 알람 목록에서는 빠지지만, 그 팩의 목소리로 이미 맞춰 둔 알람은 받아 둔 파일로 계속 울린다.
- **알람 두 개가 1분 차로 겹치면** 앞 알람의 영상이 계속 재생되는 채로 뒤 알람의 소리가 함께 난다. 끄기 한 번에 둘 다 멈추므로 막다른 곳은 아니다.
- **가로 영상은 `focusY`가 무시된다.** 세로 화면을 채우면 세로로 밀 여지가 없어서이며 사양이다(`ui/alarm/VideoCrop.kt`). 세로 초점을 쓰려면 세로 영상이 필요하다.
- **폴더블의 접힘 전환은 실기기로 확인되지 않았다.** 회전으로 대리 검증했다(`docs/RELEASE-CHECKLIST.md` T12).
- 미디어 갤러리(로드맵)는 미착수.
- **iOS 확장**: Apple의 `AlarmKit`(iOS 26)으로 기술적으로는 가능하나, 시스템이 파일 경로로 사운드를 재생해 앱을 깨우지 않으므로 **목소리를 평문으로 디스크에 둬야 한다** — 현재 암호화 모델과 충돌한다. 착수 전 제품 결정이 필요하다.
