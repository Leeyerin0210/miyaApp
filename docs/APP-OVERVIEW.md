# Miya (미야) 앱 총정리

> 2026-08-26 기준. 이 문서 하나로 앱의 컨셉·화면·기능·기술 제약을 파악하고 작업을 시작할 수 있도록 작성됨.

---

## 1. 이 앱이 뭔가

**버튜버 '미야(Miya)' 단 한 명을 위한 팬 전용 알람 앱.**

핵심 루프:

1. **미야가 목소리와 영상을 직접 올린다** (운영자가 관리자 웹으로 업로드 — TTS 아님, 실제 녹음).
2. **유저는 그걸 알람으로 쓴다** (잠금화면 위 풀스크린 기상 알람).
3. **목소리는 "테마"에 묶여 개방된다.** 테마를 받으면 그 테마의 목소리들이 열리고, 한 번 열린 목소리는 **현재 적용 중인 테마와 무관하게** 영구히 쓸 수 있다.
4. 일부 한정 테마는 **코드 입력으로만 개방되며, 코드를 모르는 유저에겐 존재 자체가 안 보인다** — UI가 아니라 서버가 가린다(§3).
5. **미야가 방송 편성표를 올리면**, 방송 알림을 켜둔 유저에게 **방송 시작 정각에 미야 목소리 풀스크린 알람**이 울린다. 요일별 **방해금지 시간**에는 울리지 않는다.

돈/코인/구매 개념 없음. 다중 스트리머/팔로우 개념 없음(미야 단일).

### 테마의 두 종류

| 종류 (`kind`) | 하는 일 |
|---|---|
| `skin` | 앱 외형(메인 이미지·강조색·폰트)을 바꾸는 비주얼 테마. "적용"할 수 있다. |
| `voicePack` | 목소리 묶음일 뿐. 개방만 되고 **적용할 수 없다.** 생일·기념일처럼 비주얼을 준비할 이유가 없는 이벤트 대사용. 표지 이미지는 선택. |

이 종류 축과 개방 방식 축(`unlockMethod`: `free`/`code`)은 서로 직교한다. "코드로만 열리는 숨김 보이스팩"이 조합으로 성립한다.

---

## 2. 화면 구성

내비게이션: Navigation Compose 미사용. `MainActivity`가 문자열 상태(`currentScreen`)로 화면을 직접 전환한다. 하단에 **플로팅 바텀 바** 5탭 — 홈 / 알람 / 테마 / 스케줄 / 설정 (`ui/components/BottomBar.kt`).

### 2.1 로그인 (`ui/login/LoginScreen.kt`, `EmailAuthScreen.kt`)

- Google 로그인 + **이메일 로그인·비밀번호 재설정**(`EmailAuthScreen`).
- **인앱 회원가입은 없다.** `AuthRepository`에 `signInWithEmail`과 `sendPasswordResetEmail`만 있다 — 계정은 Google로 만들거나 콘솔에서 만들어야 한다.

### 2.2 홈 (`ui/home/HomeScreen.kt`)

- 상단: 현재 적용 테마의 미야 메인 이미지.
- **"미야와 함께한 N일째"** D-Day (Firestore `ddays` 실연동, 관리자 웹에서 관리).
- **다음 방송 예정** 카드 — 날짜·시간·제목, 없으면 "예정된 방송이 없어요". 우측에 방송 알림 on/off 버튼. (카드의 `LIVE` 배지는 실시간 방송 상태가 아니라 고정 라벨이다.)
- 편성표 진입.

### 2.3 테마 갤러리 (`ui/shop/ShopScreen.kt`, 라우트명 `gallery`, 탭 라벨 "테마")

- 헤더 "Voice Shop" + 우상단 **코드 입력 아이콘**(+).
- **필터 칩** `전체 / 테마 / 보이스팩` + 검색창 + 3열 그리드.
- 카드: 표지가 없으면 그 테마의 강조색과 ♪ 아이콘으로 코드가 직접 그린다. 보이스팩에는 "보이스" 배지.
- 카드 탭 → **모달 바텀시트**: 아바타·이름 + 상태 버튼 + 목소리 목록.
  - 미개방 → "무료로 받기" / 적용 중 → "적용 중" / 개방+미적용 → "적용"
  - **보이스팩은 적용 버튼이 없다.** 대신 "개방 완료 · 알람에서 선택할 수 있습니다"와 목소리 개수를 보여준다.
  - 목소리 행마다 **미리듣기(▶)** 와 **"알람"** 버튼. 알람 버튼은 그 목소리가 지정된 새 알람 편집 화면으로 바로 넘긴다.
- **코드 입력 다이얼로그** (`CodeRedeemDialog.kt`): 어떤 테마가 있는지 절대 암시하지 않는다.

### 2.4 알람 (`ui/alarm/`)

- **방송 알림** 카드 (on/off, "다음 방송까지"), **방해 금지 시간 설정** 진입.
- **내 알람** 목록 + 검색 + "알람 추가".
- 편집 화면: 시간 다이얼, 이름, 반복 요일, 날짜, **목소리 선택** 또는 **영상 선택**(둘 중 하나만).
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
| 계정 | 로그인 정보, 로그아웃, 계정 삭제 — 삭제는 Cloud Function `deleteAccount`를 부르므로 **함수를 배포해야 동작한다** |
| 알람 | 스누즈(간격·횟수), 볼륨, 진동, 자동 종료, 기본 목소리 |
| 방송 알림 | 알림 on/off, 알림 목소리, **방해금지 시간**(월~일 7행) |
| 권한 | 알림·정확한 알람·전체 화면 알림·배터리 최적화 |
| 저장 공간 | 목소리·영상 용량, **영상 보관 한도**, 삭제 |
| 화면 | 다크모드, 적용 테마 |
| 정보 | 방침·약관·FAQ·문의(주소는 `SettingsLinks.kt`), 라이선스 |

### 2.8 알람 발동 화면 (`ui/alarm/AlarmActivity.kt`) — 별도 Activity

- 잠금화면 위 풀스크린. 목소리 알람이면 서비스가 반복 재생 + 진동, 영상 알람이면 **화면이** 영상과 소리를 함께 낸다(`AlarmVideoPlayer`) — 둘을 나눠 재생하면 입모양이 어긋나기 때문이다.
- 뒤로가기로 끌 수 없다.
- `singleInstance`다. 다음 알람은 새 인스턴스가 아니라 `onNewIntent`로 들어오므로, 화면이 보는 값은 인텐트가 아니라 `AlarmArgs` 상태다.
- 알람을 멈추는 길은 이 화면의 버튼만이 아니다(알림의 끄기, 자동 종료, 미루기). 그래서 `AlarmSession`이 "울리는 중"을 들고 있고, **서비스가 끄면 화면도 스스로 닫힌다.**
- 영상 알람도 설정의 알람 볼륨을 따른다(`AppSettings.volumeScale`).

### 기타

- **온보딩 코치마크** (`ui/onboarding/`): 로그인 직후 홈→알람에 3단계 말풍선 투어.
- **알람 권한 게이트** (`ui/permission/AlarmPermissionGate.kt`): 안내가 아니라 **차단**이다. 권한이 없으면 앱을 쓸 수 없다.

---

## 3. 숨김 테마 은폐 (서버에서 지켜진다)

2026-07-25 이전에는 앱 UI에서만 걸렀고 서버는 전부 공개였다. 지금은 세 층이 닫혀 있다.

| 층 | 규칙 |
|---|---|
| `themes` 목록 | `unlockMethod == 'free'`로 좁힌 쿼리만 통과. 좁히지 않은 조회는 쿼리째 거부. |
| `themes` 문서 | 코드 전용 테마는 개방한 유저에게만 문서 단위로 열림. |
| `voices`/`videos` | 소속 테마가 무료이거나 개방된 경우만. |
| `codes` | **관리자 전용.** 클라이언트는 읽을 수 없다(문서 ID가 코드 자체라 목록 조회가 곧 전량 유출). |
| `users/{uid}/unlocks/{themeId}` | 개방 기록. 무료 테마만 규칙 검증 아래 직접 생성 가능. 수정·삭제는 아무도 못 한다. |

**코드 개방은 Cloud Function `redeemCode`만 한다** (`functions/`, 리전 `asia-northeast3`). 코드를 대조하고 admin SDK로 개방 기록을 쓰며, **실패 시도를 분당 5회·시간당 20회로 제한**한다(`rateLimits/{uid}`). 없는 코드·비활성 코드·테마 없음을 구분하지 않고 **같은 에러**를 돌려준다.

### 앱이 지켜야 할 제약

- **컬렉션 전체 구독 금지.** 규칙이 검증할 수 있는 쿼리로만 물어야 한다. `AccessibleThemes`가 "읽을 수 있는 테마"를 한 곳에서 계산하고 테마·목소리·영상 저장소가 공유한다.
- 개방 목록이 바뀌면 하위 리스너를 다시 붙인다(`flatMapLatest`). 규칙이 다른 문서(`unlocks`)에 기대고 있어서, 떠 있는 리스너는 개방 사실을 스스로 모르고 조건이 어긋나면 `PERMISSION_DENIED`로 끊긴다.
- **모든 `themes` 문서에 `unlockMethod`가 있어야 한다.** 없으면 목록 쿼리에 안 잡혀 갤러리에서 조용히 사라진다. 관리자 웹이 항상 쓴다.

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
- **백엔드**: Firebase — Auth(구글·이메일), Firestore, Storage, **Cloud Functions**(Blaze 요금제 필요)
- **로컬**: Room **v13**(`alarms`, `stream_schedules`, `app_settings`, `broadcast_settings`, `dnd_windows`, `ddays`), SharedPreferences.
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
| 앱 단위 테스트 (23개 파일 · 143개) | `./gradlew :app:testDebugUnitTest` |
| 앱 정적 검사 (오류 0) | `./gradlew :app:lintRelease` |
| 앱 빌드 | `./gradlew :app:assembleDebug` |
| DB 이관 (기기 필요) | `./gradlew :app:connectedDebugAndroidTest` |
| 보안 규칙 (41개 — Firestore 25 + Storage 16, 에뮬레이터) | `cd tests && npm test` — Java 필요, `tests/README.md` 참고 |
| 관리자 웹 접근 경로 (6개) | `tests/admin-access.test.mjs` — **기본 `npm test`에 들어 있지 않다.** 파일을 지정해 따로 돌린다 |
| Cloud Function (8개) | `cd functions && npm test` |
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
                    unlockMethod: "free"|"code",   ← 반드시 존재
                    kind: "skin"|"voicePack"
voices/{voiceId}    themeId, name, audioUrl
videos/{videoId}    themeId, name, videoUrl, durationSec,
                    focusX, focusY             ← 잘라 채울 때 가운데에 둘 지점(0~1)
codes/{CODE}        themeId, active            ← 문서 ID가 코드. 대문자. 관리자 전용
schedules/{id}      date("2026-07-25"), startTime("20:00", 없으면 시간 미정),
                    title, description, category
ddays/{id}          title, date, emoji, mainImage, repeatsYearly, baseYear, order
notices/{id}        title, body, mainImage, pinned      ← 공지 화면·홈 카드
users/{uid}         appliedThemeId             ← 앱이 쓰는 것은 이 필드뿐이다
  └ unlocks/{themeId}   unlockedAt, via: "free"|"code"   ← 개방 기록
admins/{uid}        문서가 있으면 관리자
rateLimits/{uid}    failures[]                 ← 함수 전용, 클라이언트 접근 차단
```

**기본 테마는 문서 ID가 아니라 `isDefault: true`로 찾는다.** 관리자 웹으로 만든 테마는 자동 생성 ID를 가지므로 ID를 코드에 박으면 안 된다(실제로 그 불일치로 신규 유저 홈이 비어 있었다).

시드: `scripts/seed-firestore.mjs`, 정규화: `scripts/normalize-themes.mjs`

---

## 7. 파일 맵

```
app/src/main/java/com/nemuria/miya/
├── MainActivity.kt              # 화면 전환 + 바텀바 + 권한 게이트
├── ui/theme/                    # MiyaColors, Theme(MiyaTheme), Type, ThemeManager
├── ui/components/               # SoftComponents, GothicComponents, BottomBar ...
├── ui/login/ home/ shop/ alarm/ schedule/ notice/ settings/ onboarding/ permission/
├── service/                     # AlarmService(포그라운드), VideoPlaybackWatchdog, AlarmSession
├── receiver/                    # AlarmReceiver, BootReceiver
├── data/repository/
│   ├── AccessibleThemes.kt      # "읽을 수 있는 테마" 단일 계산 지점
│   └── ThemeDocMapping.kt       # 문서→도메인 순수 변환 (테스트 대상)
admin/                           # 관리자 웹 (React + Vite, Firebase Hosting)
functions/                       # Cloud Functions (redeemCode, deleteAccount)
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

- 홈의 `LIVE` 배지는 고정 라벨이다. 실시간 방송 상태 연동은 안 돼 있다.
- **Storage 파일은 Firestore와 같은 규칙으로 닫혔다**(2026-08-02). `storage.rules`가 `firestore.get()`으로 소속 테마를 짚어 개방 여부를 판정한다. 앱은 목소리·영상을 Storage SDK로 받고, 이미지는 Coil 인터셉터가 `Authorization` 헤더를 붙인다. **남은 일: `scripts/revoke-storage-tokens.mjs`를 아직 돌리지 않았다면 예전 `?token=` URL이 살아 있어 규칙이 무력하다** — 배포 순서는 `scripts/README.md` 참고.
- **어드민은 브라우저에서 직접 봐야 한다.** 토큰을 없앤 뒤로 어드민은 SDK(`getBlob`)로 파일을 받는데 그건 XHR이라 **버킷에 CORS 설정이 있어야 한다**(`cors.json`, 2026-08-24 최초 적용). 규칙 테스트와 앱으로만 검증하면 어드민에서 이미지가 안 뜨는 것을 놓친다.
- 무료 보이스팩을 내리는 수단이 없다. 코드 전용 팩은 코드를 비활성화하면 되지만, 무료 팩은 테마 문서를 지워야 한다.
- **알람 두 개가 1분 차로 겹치면** 앞 알람의 영상이 계속 재생되는 채로 뒤 알람의 소리가 함께 난다. 끄기 한 번에 둘 다 멈추므로 막다른 곳은 아니다.
- **가로 영상은 `focusY`가 무시된다.** 세로 화면을 채우면 세로로 밀 여지가 없어서이며 사양이다(`ui/alarm/VideoCrop.kt`). 세로 초점을 쓰려면 세로 영상이 필요하다.
- **폴더블의 접힘 전환은 실기기로 확인되지 않았다.** 회전으로 대리 검증했다(`docs/RELEASE-CHECKLIST.md` T12).
- 미디어 갤러리(로드맵)는 미착수.
- **iOS 확장**: Apple의 `AlarmKit`(iOS 26)으로 기술적으로는 가능하나, 시스템이 파일 경로로 사운드를 재생해 앱을 깨우지 않으므로 **목소리를 평문으로 디스크에 둬야 한다** — 현재 암호화 모델과 충돌한다. 착수 전 제품 결정이 필요하다.
