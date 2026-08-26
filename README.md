# 🌙 미야 (Miya)

버튜버 **네무리아 미야** 팬을 위한 안드로이드 알람·대시보드 앱입니다. 미야의 목소리와
영상으로 알람을 맞추고, 방송 편성표·공지·기념일을 한 화면에서 봅니다.

앱만 있는 저장소가 아닙니다. **앱 · 관리자 웹 · Cloud Functions · 보안 규칙 · 규칙
테스트 · 운영 스크립트**가 한곳에 있습니다.

| 경로 | 무엇 | 스택 |
|---|---|---|
| `app/` | 안드로이드 앱 | Kotlin, Jetpack Compose, Hilt, Room, Coil |
| `admin/` | 미야가 콘텐츠를 올리는 관리자 웹 | React 19 + Vite + TypeScript (Hosting 사이트 `miya-admin`) |
| `functions/` | Cloud Functions — `redeemCode`, `deleteAccount` | TypeScript (Firebase Functions v2, onCall) |
| `tests/` | Firestore·Storage **보안 규칙** 테스트 | node:test + Firebase 에뮬레이터 |
| `scripts/` | 시드·토큰 폐기 등 운영 스크립트 | Node (서비스 계정 필요) |
| `docs/` | 설계·QA·출시 문서 | — |

---

## 무엇을 하는 앱인가

- **목소리 알람** — 미야가 녹음한 목소리로 울립니다. 코인이 아니라 **테마별로 개방**되며,
  받은 파일은 기기에서 AES-256/GCM으로 암호화해 보관하고 재생은 메모리에서만 합니다.
  TTS는 쓰지 않습니다.
- **영상 알람** — 최대 30초·20MB 영상이 전체화면으로 재생됩니다. 미야가 어드민에서 찍어 둔
  **초점**을 기준으로 잘라 채우므로 기기 비율이 달라도 얼굴이 가운데에 옵니다.
  받아 둔 영상은 유저가 정한 보관 한도 안에서 **오래 안 쓴 것부터** 정리됩니다.
- **방송 알람** — 편성표의 방송 시작 정각에 미야 목소리로 알립니다. 요일별 **방해금지
  시간**을 두면 그 시간대는 건너뜁니다.
- **알람의 기본기** — 요일 반복 재예약, 재부팅 복구, 스누즈(재부팅을 넘겨서도 살아남음),
  자동 종료, 재생 실패 시 시스템 알람음 폴백.
- **홈 · 편성표 · 공지 · D-Day** — 함께한 날 수, 다음 방송, 기념일 카운터, 공지.
- **테마** — 무료 개방과 코드 개방이 있습니다. 코드로 여는 숨김 테마는 **서버가 문서째
  가립니다**(클라이언트 필터가 아닙니다).

---

## 화면

`MainActivity` 하나가 상태 문자열로 전환합니다 — `login` · `email_auth` · `home` ·
`alarm` · `gallery`(탭 라벨 "테마") · `schedule` · `notice` · `profile`(설정).

알람이 울릴 때 뜨는 화면만 별도 액티비티입니다(`ui/alarm/AlarmActivity.kt`). 잠금화면
위에 떠야 하고 `singleInstance`로 동작해야 해서 본체와 분리돼 있습니다.

설정은 `SettingsHost`가 스택으로 관리합니다 — 계정 / 알람 / 방송 알림 / 방해금지 /
권한 / 저장 공간 / 화면 / 정보 / 라이선스.

---

## 아키텍처

**단일 모듈 + 패키지로 레이어 분리**입니다. 멀티 모듈로 나눌 수 있게 경계는 지켰습니다.

```text
com.nemuria.miya
├── domain          # 순수 코틀린. 안드로이드 의존성 없음
│   ├── model       # 알람·설정·영상 재생 규칙 등. 판정 로직을 여기 순수 함수로 둔다
│   └── repository  # 저장소 인터페이스
├── data
│   ├── local       # Room DB, 엔티티, DAO, 미뤄둔 알람 저장소
│   └── repository  # 저장소 구현 (Firestore / Storage / 파일)
├── ui              # Compose 화면과 ViewModel (feature 단위)
├── service         # AlarmService(포그라운드), 영상 재생 감시자, 알람 세션 신호
├── receiver        # AlarmReceiver, BootReceiver
├── di              # Hilt 모듈
└── util            # AlarmScheduler, 암호화, 방해금지 판정, 루팅 검사 등
```

- **MVVM + Repository**, Hilt DI, Coroutines/Flow.
- **화면 전환에 Navigation Compose를 쓰지 않습니다.** `MainActivity`가 문자열 상태와
  `AnimatedContent`로 전환합니다. `navigation-compose` 의존성은 남아 있지만 `NavHost`는
  없고, 실제로 쓰는 것은 `hilt-navigation-compose`의 `hiltViewModel()`뿐입니다.
- **테스트 가능성** — 알람이 울리는 순간은 프레임워크가 얽혀 검증이 어렵습니다. 그래서
  "다음에 언제 울릴지"(`AlarmTimes`), "몇 번 더 미룰 수 있는지"(`SnoozePolicy`), "영상을
  어디에 놓을지"(`VideoCrop`), "무엇을 지울지"(`VideoStorageBudget`) 같은 **판정만 순수
  함수로 빼서** 단위 테스트로 못 박았습니다.

### 로컬 저장

- **Room (스키마 버전 13)** — `alarms`, `stream_schedules`, `app_settings`,
  `broadcast_settings`, `dnd_windows`, `ddays`.
  유저의 알람은 서버에 사본이 없습니다. 그래서 **파괴적 폴백을 쓰지 않고** 스키마를
  `app/schemas/`에 커밋하며, 버전을 올릴 때마다 `MiyaDatabase.MIGRATIONS`에 이관을 적고
  기기에서 `MigrationTestHelper`로 확인합니다.
  (`ddays` 테이블은 쓰이지 않는 잔재입니다 — D-Day는 Firestore에서 읽습니다.)
- **SharedPreferences** — 테마 캐시(적용 테마·강조색·메인 이미지 URL), 미뤄둔 알람,
  온보딩 완료 여부.
- **내부 파일** — `files/voices/*.enc`, `files/videos/*.enc` + 초점을 적은 `*.meta`.

---

## 테마 시스템

**테마 문서가 정하는 것은 강조색 두 개(라이트/다크)와 폰트, 메인 이미지뿐입니다.**
바탕색·글자색은 앱 고정 상수이고, 나머지 색 슬롯은 강조색에서 파생됩니다
(`ui/theme/MiyaColors.kt`).

예전 스키마의 `lightTheme` / `darkTheme` 블록(배경·surface·onSurface를 통째로 지정)은
더 이상 쓰지 않습니다. 구 문서의 `primary` 단일 필드는 읽기만 호환됩니다.

| 필드 | 뜻 |
|---|---|
| `name` | 테마 이름 |
| `primaryLight` / `primaryDark` | 라이트·다크 모드의 강조색 |
| `fontType` | `GOTHIC` \| `DEFAULT` |
| `mainImage` | 홈 히어로 이미지 URL |
| `kind` | `SKIN`(외형) \| `VOICE_PACK`(목소리만) |
| `unlockMethod` | `free` \| `code` |
| `isDefault` | 기본 테마 표시. 문서 ID를 코드에 박지 않기 위한 장치 |

---

## Firestore 데이터 구조

| 컬렉션 | 주요 필드 | 쓰는 쪽 |
|---|---|---|
| `themes` | 위 표 참고 | 앱 읽기 / 어드민 쓰기 |
| `voices` | `themeId`, `name`, `audioUrl` | 앱 읽기 / 어드민 쓰기 |
| `videos` | `themeId`, `name`, `videoUrl`, `durationSec`, `focusX`, `focusY` | 앱 읽기 / 어드민 쓰기 |
| `schedules` | `date`(`YYYY-MM-DD`), `startTime`(`HH:mm`), `title`, `description`, `category` | 앱 읽기 / 어드민 쓰기 |
| `notices` | `title`, `body`, `mainImage`, `pinned` | 앱 읽기 / 어드민 쓰기 |
| `ddays` | `title`, `date`, `emoji`, `mainImage`, `repeatsYearly`, `baseYear`, `order` | 앱 읽기 / 어드민 쓰기 |
| `codes` | 개방 코드. 문서 ID가 곧 코드이며 `active`, `themeId`를 갖는다 | 어드민 쓰기 / **앱은 읽을 수 없다** — `redeemCode` 함수만 확인 |
| `users/{uid}` | `appliedThemeId` | 앱 |
| `users/{uid}/unlocks/{themeId}` | 개방 기록(`via`, `unlockedAt`). 문서의 **존재 자체**가 개방을 뜻한다 — 배열 필드로는 규칙에서 판정할 수 없어 서브컬렉션을 쓴다 | 무료는 앱이 생성(규칙이 `free`만 허용) / 코드는 `redeemCode` 함수가 생성 |

날짜·시각은 `Timestamp`가 아니라 **문자열**입니다(`date`, `startTime`). 어드민에서
사람이 그대로 읽고 고칠 수 있어야 해서입니다.

---

## 보안 모델

목소리·영상·이미지는 **다운로드 토큰(`?token=`)을 쓰지 않습니다.** 토큰은 그 자체가
권한이라 URL 한 줄이 새면 보안 규칙이 통째로 우회됩니다.

- 어드민은 업로드 후 토큰 없는 URL을 저장합니다(`admin/src/storageUrl.ts`).
- 앱은 요청에 **로그인 토큰**을 실어 보냅니다 — 목소리·영상은 Storage SDK가, 이미지는
  Coil의 `FirebaseStorageAuthInterceptor`가 붙입니다. 그래야 `storage.rules`가
  `request.auth`와 개방 여부를 보고 판정합니다.
- 받은 미디어는 **AES-256/GCM으로 암호화**해 앱 내부에만 둡니다. 키는 Android
  Keystore에 있고, 복호화 결과는 ByteArray로만 다뤄 **평문 파일을 디스크에 만들지
  않습니다**.
- 숨김 테마는 규칙이 **문서째** 가립니다.

규칙은 `firestore.rules` / `storage.rules`에 있고, `tests/`의 케이스가 에뮬레이터로
검증합니다 — 기본 `npm test`가 41개, 관리자 접근 경로 6개는 파일을 지정해 따로 돌립니다.

---

## 개발 환경

| 항목 | 값 |
|---|---|
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| JDK | 11 |
| Kotlin / AGP | 2.1.10 / 8.13.2 |
| Compose BOM | 2025.02.00 |
| Firebase BOM | 33.9.0 |
| 버전 | `versionCode 1`, `versionName 1.0.0` (첫 출시 전) |

**`app/google-services.json`이 필요합니다.** `.gitignore`에 있어 저장소에 없습니다.
서명 설정은 `keystore.properties`(예시: `keystore.properties.example`)를 채우면 동작합니다.
`scripts/`는 `service-account.json`이 있어야 돕니다.

### 명령

```bash
# 안드로이드
./gradlew :app:testDebugUnitTest        # 단위 테스트
./gradlew :app:lintRelease              # 릴리스 린트
./gradlew :app:installDebug             # 기기/에뮬레이터에 설치
./gradlew :app:connectedDebugAndroidTest # DB 이관 테스트 (기기 필요)
./gradlew :app:bundleRelease            # 서명된 AAB

# 관리자 웹
cd admin && npm run dev                 # 개발 서버
cd admin && npm test                    # vitest
cd admin && npm run lint && npm run build

# Cloud Functions
cd functions && npm test                # 빌드 + node:test

# 보안 규칙 (에뮬레이터를 띄워 순차 실행)
cd tests && npm test

# 배포
firebase deploy --only firestore:rules,storage
firebase deploy --only functions:redeemCode,functions:deleteAccount
cd admin && npm run build && firebase deploy --only hosting
```

### 검증 수단

| 대상 | 방법 | 현재 |
|---|---|---|
| 앱 판정 로직 | `:app:testDebugUnitTest` | 23개 파일 · **143개 통과** |
| 앱 정적 검사 | `:app:lintRelease` | **오류 0** |
| DB 이관 | `:app:connectedDebugAndroidTest` | 기기에서 통과 |
| 관리자 웹 | `vitest` | **114개 통과** |
| Cloud Functions | `node --test` | 통과 |
| 보안 규칙 | `cd tests && npm test` (에뮬레이터) | **41개** (Firestore 25 + Storage 16) |
| 관리자 웹 접근 경로 | `tests/admin-access.test.mjs` | 6개 — 기본 `npm test`에 들어 있지 않아 따로 돌린다 |
| 실기기 동작 | 손으로 | `docs/DEVICE-QA.md`의 T1~T18 |

알람은 AlarmManager·포그라운드 서비스·재부팅이 얽혀 있어 **유닛 테스트로는 잡히지
않습니다.** 알람 관련 변경은 반드시 `docs/DEVICE-QA.md` 절차를 기기에서 돌려야 합니다.

---

## 문서

| 문서 | 내용 |
|---|---|
| `docs/APP-OVERVIEW.md` | 앱 총정리 — 화면별 동작, 데이터 구조, 파일 맵 |
| `docs/DEVICE-QA.md` | 실기기 QA 절차 (T1~T18) — 왜 보는가 / 준비 / 실행 / 통과 기준 |
| `docs/RELEASE-CHECKLIST.md` | 출시까지 남은 일과 끝난 일, QA 기록, 수집 데이터 정리 |
| `docs/SCHEDULE-IMAGE-QA.md` | 편성표 이미지 생성 기능 QA |
| `admin/README.md`, `tests/README.md`, `scripts/README.md` | 각 도구 사용법 |

---

## 알려진 제약

- **영상 알람은 울리는 순간에 다시 받지 않습니다.** 알람을 저장할 때 미리 받아 둡니다 —
  울릴 때 네트워크가 없으면 알람이 실패하기 때문입니다. 그래서 저장 공간 정리는 알람이
  쓰는 영상을 절대 지우지 않습니다.
- **가로 영상은 `focusY`가 무시됩니다.** 세로 화면을 채우면 세로로 밀 여지가 없어서이며
  사양입니다(`VideoCrop.offsetFor`). 세로 초점을 쓰려면 세로 영상이 필요합니다.
- **폴더블의 접힘 전환은 아직 실기기로 확인되지 않았습니다.** 회전으로 대리 검증했습니다.
- iOS 앱은 없습니다. 목소리 암호화 모델과 AlarmKit의 제약이 맞물려 있어 별도 판단이
  필요합니다.
