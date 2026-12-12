# Miya (미야) 앱 총정리

> 2026-08-26 기준(방송 알림·개인정보·치지직 로그인 부분은 2026-12-09 갱신). 이 문서 하나로 앱의 컨셉·화면·기능·기술 제약을 파악하고 작업을 시작할 수 있도록 작성됨.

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

### 2.1 로그인은 선택이다 (`ui/settings/AccountSettingsScreen.kt`)

**로그인하지 않아도 앱은 전부 돌아간다.** 앱을 켜면 바로 홈이고, 알람·기본 테마·방송 알림에 계정이 필요 없다. 로그인은 **구독자 전용 테마·목소리를 열고 팔로우 날짜로 날짜를 세는 데만** 쓴다. 설정 > 계정에서 "치지직으로 로그인"을 누르면 된다.

**로그인하지 않으면 세션이 없다.** 잠기지 않은 콘텐츠(테마·목소리·영상·공지·방송 상태·업데이트 안내)는 보안 규칙이 누구에게나 열어 둔다(§3). 예전에는 앱이 켜질 때 익명 세션을 만들고 규칙이 모든 읽기에 `request.auth`를 요구했지만, API 키가 APK에 실려 나가 누구나 세션을 만들 수 있어 문턱 구실을 거의 못 했고 처리방침에 적을 식별자만 하나 늘렸다. 그래서 2026-12-12에 걷어냈다. 옛 버전이 만든 익명 세션은 `MiyaApplication`이 시작할 때 버린다.

- 로그아웃과 "내 기록 지우기"는 `signOut()`으로 세션 없는 상태로 돌아간다.
- **치지직 로그인 흐름**(`ChzzkLoginRepository`, 서버 `chzzkAuthCallback`·`redeemLoginTicket`): 앱이 PKCE(state·verifier)를 만들어 `miya_login` SharedPreferences에 두고 브라우저로 치지직 인증 화면을 연다 → 치지직이 서버 함수 `chzzkAuthCallback`로 돌려보냄 → 서버가 `code`를 토큰으로 바꾸고 `users/me`로 채널 id만 확인해 일회용 로그인 티켓(`loginTickets`, TTL)을 만들고 앱 딥링크로 돌려보냄 → 앱이 티켓과 verifier로 `redeemLoginTicket`을 불러 `members/{uid}`를 만들고 Firebase 커스텀 토큰(uid = `chzzk_{channelId}`)을 받아 로그인한다. 팬의 치지직 토큰은 저장하지 않고 버린다.
- **서버에 저장하는 것(로그인한 사람만, `members/{uid}`)**: `channelId`, `subscribed`, `subMonth`, `tier`, `followDate`, `syncedAt`, `grantedSubMonth`, `grantedUntil`, `grantNote`, `claim`, `createdAt`, `lastSeenAt`, `lastRefreshAt`. **닉네임은 저장하지 않는다.** 구독자·팔로워 목록 원본도 저장하지 않는다(로그인한 회원과 겹치는 사람만 반영하고 버린다).
- **기기에만 있는 것**: 날짜 기준(`miya_date_anchor`), 구독 상태 캐시(`miya_entitlement`), 로그인 진행 중 값과 마지막 확인 시각(`miya_login`).
- 로그아웃은 서버 기록을 남긴다. **"내 기록 지우기"**(`deleteMyData`)가 `members/{uid}`와 Auth 사용자를 지운다. 둘 다 설정 > 계정에 있다.
- 방송 알림을 켜면 FCM 푸시 토큰이 생긴다. 토큰은 토픽 구독에만 쓰이고 **우리 서버로 오지 않는다**(`onNewToken`은 비어 있다). 끄면 `deleteToken()`으로 지운다.
- **개인정보 처리 안내**(설정 > 정보, `InfoSettingsScreen.PrivacyInfoScreen`)가 위 내용을 그대로 밝힌다. 화면의 문구는 코드와 묶여 있으니 저장 필드를 바꾸면 함께 고친다. 근거는 `docs/superpowers/specs/2026-12-09-chzzk-login-subscriber-design.md` §8.
- **보유 기간**: 지금은 "내 기록 지우기 전까지"다. 설계에 있던 1년 미사용 회원 정리 함수는 **아직 없다** — 출시 전 필수 작업으로 `docs/RELEASE-CHECKLIST.md`에 올려 뒀다. 처리방침에는 자동 삭제를 약속하지 않았다.

### 2.2 홈 (`ui/home/HomeScreen.kt`)

- 상단: 현재 적용 테마의 미야 메인 이미지.
- **"미야와 함께한 N일째"** 날짜 카운터는 **팬의 날짜로 센다.** 로그인해 팔로우 날짜가 있으면 그 날을, 없으면 앱을 처음 쓴 날(기기의 `miya_date_anchor`)을 기준으로 하고 출처를 작은 아이콘으로 보여 준다. 문구는 어느 쪽이든 같다. **이 버전을 처음 실행하는 기존 유저의 카운터는 그날부터 다시 센다.** 그 밖의 D-Day(`ddays`)는 Firestore에서 읽고 관리자 웹에서 관리한다.
- **다음 방송 예정** 카드 — 날짜·시간·제목, 없으면 "예정된 방송이 없어요". 우측에 방송 알림 on/off 버튼.
- 카드의 **`LIVE` 배지는 실제 방송 상태를 따른다**(Firestore `liveStatus/miya`). 서버가 5분 넘게 확인하지 못했으면(`checkedAt`) 모르는 것으로 보고 숨긴다. 방송 중일 때 카드를 누르면 치지직 방송 페이지(`https://chzzk.naver.com/live/0954dd30ea5bb7e75a551b876f9de917`)가 열린다.
- 편성표 진입.
- **창이 넓으면**(스케줄과 같은 기준) 메인 이미지는 그대로 위에 넓게 두고, 다음 방송·기념일·공지 카드를 한 줄에 나란히 놓는다. 기념일·공지는 높이의 1.2배 폭(높이 최소 150dp, 내용이 길면 그만큼 커진다)이고 다음 방송이 남는 폭을 갖는다. 방송 제목은 폰과 넓은 창 모두 두 줄에서 자른다. 이미지를 왼쪽 칸에 세로로 세우면 좁고 긴 칸에 맞춰 잘려 얼굴만 확대돼서 그렇게 하지 않았다.

### 2.3 테마 갤러리 (`ui/shop/ShopScreen.kt`, 라우트명 `gallery`, 탭 라벨 "테마")

- 헤더 "테마".
- 필터 칩(`전체/테마/보이스팩`)과 보이스팩 전용 목록은 없다. 검색창(테마 이름만 찾는다) + 3열 그리드. 창 폭이 600dp를 넘으면(펼친 폴더블·태블릿) 썸네일이 150dp 안팎이 되게 4~6열로 늘린다.
- 카드: 표지가 없으면 그 테마의 강조색과 ♪ 아이콘으로 코드가 직접 그린다.
- 검색창 아래에 "테마를 꾹 누르면 보이스팩을 볼 수 있어요" 안내가 있다.
- **짧게 누르면 바로 적용**한다(받기 단계는 없다). 이미 적용 중이면 "적용 중"으로 누를 수 없다.
- **꾹 누르면 바텀시트**(짧은 진동과 함께). 시트는 그 테마의 메인 컬러로 칠해진다 — 위쪽 표지·이름·컬러 띠, 그 테마에 **연결된 보이스팩** 목록, 맨 아래 "이 테마 적용하기" 버튼. 적용 버튼도 같은 색이다. 연결된 팩이 없으면 "아직 보이스팩이 없어요".
  - 보이스팩 행은 펼치면 **미리듣기(▶)** 와 **"알람"** 버튼이 나온다. 알람 버튼은 그 목소리가 지정된 새 알람 편집 화면으로 바로 넘긴다. 시트를 닫으면 재생 중인 목소리를 멈춘다.
  - **잠긴 테마**는 메인 이미지 대신 공개 표지(흐린 이미지)를 쓰고 자물쇠와 "구독 N개월부터"를 얹는다. 꾹 눌러 시트는 열리지만 적용 대신 잠금 시트를 띄운다. 잠긴 보이스팩도 자물쇠로 보이고 누르면 잠금 시트를 띄운다.
- **구독자 잠금**: 테마·보이스팩에 `minSubMonth`(구독 N개월부터)가 있으면 갤러리에 잠금이 보이고, 조건을 채운 로그인 유저만 적용·미리듣기·알람 지정을 할 수 있다. 서버도 막는다 — 잠긴 파일의 Storage 메타데이터 `minSubMonth`를 규칙이 Auth 커스텀 클레임 `subMonth`와 비교한다(§3). 잠긴 스킨은 공개 `cover`(갤러리)와 잠긴 `main`(홈)을 따로 둔다. 설정의 목소리 선택에도 같은 잠금이 걸린다.
- **구독이 끝난 목소리**: 이미 맞춰 둔 알람이 잠긴 목소리를 쓰고 있으면, 울릴 때 기기에 캐시된 구독 상태로 판정해 잠겼다면 **기본 알람음으로 대신 울린다.** 알람이 안 울리는 일은 없다.

### 2.4 알람 (`ui/alarm/`)

- **방송 알림** 카드 (on/off, "다음 방송까지"), **방해 금지 시간 설정** 진입.
- **내 알람** 목록 + 검색 + "알람 추가".
- 편집 화면: 시간 다이얼, 이름, 반복 요일, 날짜, **목소리 선택** 또는 **영상 선택**(둘 중 하나만).
- 목소리 고르기 화면은 테마별로 묶은 목록 하나다. (예전엔 "보유한 음성 / 테마별 보기" 두 탭이 있었는데, 개방이 없어지면서 두 탭의 내용이 같아져 합쳤다.)
- 영상은 **고르는 시점에 받아 암호화해 둔다.** 울릴 때 받게 두면 네트워크가 없을 때 알람이 실패한다. 상한은 30초·20MB.
- 알람 편집 중에는 바텀 바 숨김. 단, **창이 넓으면 두 칸**이다(스케줄과 같은 기준). 왼쪽에 목록, 오른쪽에 편집 화면을 두고 편집 중에도 바텀 바를 남긴다. 연 알람은 목록에서 테두리로 표시한다.

### 2.5 주간 편성표 (`ui/schedule/ScheduleScreen.kt`)

- 주간 캘린더 + 이전/다음 주·달 이동, "다가오는 일정", 휴방 표시.
- 날마다 한 줄씩 이어 붙인 일정 목록이 달력과 서로 따라간다. 방송 없는 날도 하루 한 줄("방송이 없어요")이다. "다가오는 일정"은 목록에 다 보이는 마지막 날 뒤의 일정이다.
- **창이 넓으면 두 칸이다**(펼친 폴더블·태블릿, `ui/components/WindowLayout.kt`의 폭 600dp·높이 560dp 기준). 왼쪽에 늘 펼친 월간 달력과 다가오는 일정, 오른쪽에 창 높이를 다 쓰는 일정 목록. 접은 화면·보통 폰·가로로 눕힌 폰은 한 칸이다. 홈·알람·설정·테마 갤러리도 넓은 창 배치가 있다(각 절). 공지는 아직 없다.

### 2.6 공지 (`ui/notice/NoticeScreen.kt`)

- 미야가 어드민에서 올린 공지 목록. 고정(`pinned`)이 위로 온다. 홈 카드에서 들어간다.

### 2.7 설정 (`ui/settings/SettingsHost.kt`, 라우트명 `profile`, 탭 라벨 "설정")

`SettingsHost`가 스택으로 하위 화면을 오간다(`NavHost`가 아니라 `mutableStateListOf`, 접고 펼 때 남도록 `rememberSaveable`). **창이 넓으면 두 칸**이다. 왼쪽에 설정 목록, 오른쪽에 고른 묶음(처음엔 계정)을 두고, 묶음 안의 하위 화면(방해금지 시간·라이선스 등)도 오른쪽 칸에서 연다. 스택을 한 칸과 같이 쓰므로 펼친 채 연 화면이 접은 뒤에도 그대로 보인다.

| 하위 화면 | 내용 |
|---|---|
| 알람 | 스누즈(간격·횟수), 볼륨, 진동, 자동 종료, 기본 목소리 |
| 방송 알림 | 알림 on/off(꺼 두면 FCM 토큰이 없다, 오프라인이면 "연결 대기 중"), 편성표에 없는 방송(풀스크린 / 일반 알림 / 끔), 알림 목소리, **방해금지 시간**(월~일 7행) |
| 권한 | 알림·정확한 알람·전체 화면 알림·배터리 최적화 |
| 저장 공간 | 목소리·영상 용량, **영상 보관 한도**, 삭제 |
| 화면 | 다크모드, 적용 테마 |
| 정보 | 버전, **개인정보 처리 안내**(처리방침 — 로그인한 경우에만 치지직 채널 id·구독 정보를 서버에 저장한다는 것, 보관·삭제 방법, FCM 토큰이 Google로 가는 사정), 라이선스, 문의(주소는 `SettingsLinks.kt`) |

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
| `members/{uid}` | **본인 문서만** | **아무도 못 함**(Cloud Function만) |
| 잠긴 Storage 파일(메타데이터 `minSubMonth` > 0) | 클레임 `subMonth` ≥ `minSubMonth`인 로그인 유저, 관리자 | 관리자 |
| 규칙에 적지 않은 컬렉션·경로 | **아무도 못 함** | 아무도 못 함 |

판정은 "로그인했는가" 하나다. 유저마다 다른 테마를 내보내지 않으므로 규칙이 다른 문서를 짚을 일이 없고, Storage 규칙이 Firestore를 한 번도 조회하지 않는다.

### 알아 둘 것

- **클레임 반영은 최대 1시간 늦다.** `subMonth` 클레임은 ID 토큰을 새로 받을 때 실린다. "지금 확인" 뒤에는 앱이 토큰을 강제로 새로 받는다. 구독이 끝난 뒤 최대 1시간 더 받을 수 있는 것은 받아들였다.
- **알람이 울리는 순간의 잠금 판정은 캐시를 쓴다.** 네트워크를 기다리다 알람이 늦으면 안 되므로 기기의 `miya_entitlement` 사본으로 정한다.

- **`draft`는 서버가 가리지 않는다.** 앱(`AccessibleThemes`)과 기본 테마 계산(`ThemeManager`)이 걸러낼 뿐, Firestore를 직접 짚는 사람에게는 보인다. 규칙 테스트가 이 사실을 못박아 두었다(`tests/rules.test.mjs` 4번).
- **잠기지 않은 콘텐츠는 누구나 읽는다.** 어차피 모두에게 공개하는 것이라 문턱을 두지 않는다(2026-12-12까지는 익명 세션을 요구했다). 구독자 전용 파일만 Storage 메타데이터 `minSubMonth`와 토큰의 `subMonth` 클레임으로 잠근다. 다운로드 토큰 URL을 쓰지 않는 이유는 그대로다 — 토큰 URL은 이 잠금을 우회한다.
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
- **백엔드**: Firebase — Auth(익명), Firestore, Storage, Cloud Messaging(토픽). **Cloud Functions가 있다**(`functions/`, 전부 asia-northeast3) — 방송 감지 `pollChzzkLive`와 치지직 로그인·구독자 동기화 함수들이다(아래 "서버 함수"). 그래서 프로젝트가 **Blaze 요금제**여야 한다. (한정 테마 시절의 `redeemCode`·`deleteAccount`와는 무관하다.)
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
members/{uid}       uid = chzzk_{channelId}. 로그인한 사람만. 본인만 읽고 서버만 쓴다
                    channelId, subscribed, subMonth, tier, followDate, syncedAt,
                    grantedSubMonth, grantedUntil, grantNote, claim,
                    createdAt, lastSeenAt, lastRefreshAt   ← 닉네임·목록 원본은 없다
themes/voicePacks   + minSubMonth(없으면 모두 공개)
voicePacks/{id}     themeIds: string[]         ← 이 팩이 속한 테마들(공용 팩이면 여러 개). 어드민에서 하나 이상 골라야 저장된다
loginTickets/{id}   일회용 로그인 티켓. expiresAt에 TTL 정책
streamerLinkStates/{state}  미야 연동 진행용. expiresAt에 TTL 정책
private/chzzkStreamer       미야의 치지직 토큰(암호화). 규칙상 아무도 못 읽는다
```

**연결 없는 보이스팩의 임시 처리**: `themeIds`가 비었거나 가리키는 테마가 모두 지워졌거나 작업 중(`draft`)이면, 그 팩은 **기본 테마(`isDefault`, 없으면 첫 테마)의 시트**에 함께 보인다. 기존 팩을 모두 연결하면 이 처리를 걷어낸다.

**미야 토큰은 Firestore에 AES-256-GCM으로 암호화해 둔다**(`private/chzzkStreamer`). 키(`TOKEN_ENC_KEY`)만 Secret Manager에 있다. 설계 초안은 토큰 자체를 Secret Manager에 두는 것이었지만, 치지직 Refresh Token이 **일회용**이라 갱신 순간 두 실행이 겹치면 한쪽이 토큰을 잃는다. 읽기-갱신-쓰기를 **트랜잭션 리스(lease)** 로 묶어야 해서 트랜잭션이 되는 Firestore에 두었다. 앱·관리자 웹에는 내려가지 않는다.

**로그인하지 않은 유저의 문서는 없다.** 방송 알림을 켠 유저 목록도 우리에게 없다 — 구독자 관리는 FCM 토픽이 한다. 적용 중인 테마도 기기의 SharedPreferences에만 있다. 예전엔 `users/{uid}.appliedThemeId`에 사본을 뒀지만, 익명 세션이라 다른 기기에서 읽힐 수 없어 쓰기만 하고 읽히지 않는 값이었다.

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
functions/                       # Cloud Functions — 방송 감지, 치지직 로그인, 구독자·팔로워 동기화 (§6 서버 함수)
admin/                           # 관리자 웹 (React + Vite, Firebase Hosting)
tests/                           # Firestore·Storage 보안 규칙 테스트
scripts/                         # 시드·정규화 스크립트
docs/superpowers/specs|plans/    # 설계 문서·구현 플랜
```

비즈니스 로직(건드리지 말 것): `domain/`, `data/`, `di/`, `util/`, `receiver/`, `service/`

**디자인 작업의 안전 경계**: ViewModel의 public API(uiState 필드, 콜백 시그니처)를 유지하면 화면 Composable 내부는 자유롭게 갈아엎어도 된다.

**관리자 웹(`admin/`) 탭**: 테마 · 목소리 / 방송 스케줄 / 스케줄표 이미지 / D-Day / 공지 / **치지직 연동**(`/chzzk`, 미야 계정 연동·토큰 만료·동기화 상태, 회원 권한 주기). 잠긴 스킨의 미리보기 표지 자동 생성은 브라우저에서 이미지를 흐리게 처리하므로 **Chrome/Edge가 필요하다**(Safari는 거부). **스케줄표 이미지**(`/schedule-image`, `admin/src/schedule-image/`)는 `schedules` 컬렉션을 읽어 주간 편성표 PNG를 만들어 로컬로 내려받기만 한다 — Firestore에도 Storage에도 아무것도 쓰지 않는다. 카드 문구는 화면에서 고칠 수 있지만 그 수정은 이미지에만 반영되고, 실제 일정 데이터는 바뀌지 않는다.

배경·카드 PNG(`admin/src/schedule-image/assets/*.png`, `positions.json`)는 **생성물이다.** PSD에서 `scripts/extract-schedule-assets.mjs`로 뽑아낸 것이라 손으로 고치면 안 된다. 디자인이 바뀌면 PSD를 고친 뒤 스크립트를 다시 돌려서 에셋을 갱신한다(사용법은 `scripts/README.md`). 폰트(`assets/fonts/*.otf`, `*.ttf`)는 woff2로 바꾸지 않고 원본을 그대로 커밋해 뒀다 — 산돌 어그로체 라이선스가 임베딩은 허용해도 폰트 파일 자체의 수정은 금지하기 때문이다.

### 서버 함수 (`functions/src/index.ts`, asia-northeast3)

| 함수 | 종류 | 하는 일 |
|---|---|---|
| `pollChzzkLive` | 스케줄 1분 | 방송 감지 → FCM 토픽 `miya_live` |
| `chzzkAuthCallback` | HTTPS | 팬 로그인 콜백. 채널 id 확인 후 로그인 티켓 발급, 딥링크 복귀 |
| `redeemLoginTicket` | callable | 티켓(+PKCE) 확인 → `members` 생성 → 커스텀 토큰 |
| `startStreamerLink` / `chzzkStreamerCallback` | callable / HTTPS | 관리자 웹에서 미야 계정 연동 |
| `refreshStreamerToken` | 스케줄 매일 04:00 | 미야 Refresh Token 갱신(일회용) |
| `syncSubscribers` | 스케줄 30분 | 구독자 목록 → 회원 `subMonth`/`tier`/`subscribed`·클레임 |
| `syncFollowers` | 스케줄 매일 05:00 | 팔로워 목록 → 회원 `followDate` |
| `refreshNow` | callable | "지금 확인". 유저당·전체 1분 제한 |
| `grantSubMonth` | callable(관리자) | 운영자 직접 권한(개월·만료·사유) |
| `deleteMyData` | callable | 내 기록 지우기 |

---

## 8. 알려진 상태 / 미완성

- **치지직 로그인·구독자 잠금의 한계**
  - 구독 상태 변화는 클레임에 **최대 1시간** 늦게 반영된다("지금 확인"을 누르면 강제로 새로 받는다).
  - **알람이 울리는 순간의 잠금 판정은 기기에 캐시된 구독 상태를 쓴다.** 그 사이 구독이 끝났어도 다음 갱신 전까지는 캐시를 따른다.
  - 치지직 구독 API의 **`month`가 누적인지 연속인지, 해지 뒤 초기화되는지 아직 확인하지 못했다.** 미야 채널 구독을 연 뒤 실제 값으로 확인한다(spec §10-3). 팔로우 날짜의 형식·시간대와 목록 호출 제한도 같다.
  - **커스텀 스킴 딥링크는 앱의 진위를 증명하지 못한다.** PKCE 결합이 가로채기는 막지만, 악의적인 앱이 **자기가** 로그인을 시작하는 것은 막지 못한다(막으려면 App Links가 필요하다).
  - **장기 미사용 회원 정리 함수가 없다.** 보유는 "내 기록 지우기 전까지"이며 출시 체크리스트의 필수 작업이다.
  - 미야 토큰 갱신이 실패하면 30일 안에 관리자 웹에서 다시 연동해야 한다. 알림 로그 문구는 `docs/RELEASE-CHECKLIST.md` §1-11.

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
