# 온보딩 제거 및 단일 스트리머(miya) 전환 설계

## 배경

miyaApp은 원래 여러 스트리머를 지원할 수 있는 구조(Firestore `streamers` 컬렉션, `Artist` 도메인 모델, 유저별 `followedArtistIds` 배열, `HorizontalPager` 기반 다중 아티스트 홈 화면)로 구현되어 있었다. 실제로는 miya 한 명의 팬을 위한 앱으로 서비스할 예정이므로, "여러 스트리머 중 팔로우할 대상을 고르는" 온보딩 플로우와 그 하위 구조를 제거하고, 앱이 항상 miya(`nemuria_miya`) 한 명만을 대상으로 동작하도록 단순화한다.

## 스코프

**포함:**
- 온보딩 화면(아티스트 검색/선택) 제거
- 온보딩 제거로 인해 깨지는 다운스트림 정리 (HomeScreen의 다중 아티스트 렌더링, `followedArtistIds` 의존 로직, ViewModel의 스트리머 분기, ThemeManager의 streamerId 파라미터)
- 로그인 이후 진입 플로우를 "바로 HomeScreen"으로 변경

**제외 (별도 작업으로 남김):**
- 로그인 자체 제거 — 로그인은 유지한다. 차후 테마 구매 기능과 D-Day/기념일 기능이 uid 기반으로 동작해야 하기 때문.
- D-Day/기념일 날짜를 하드코딩에서 Firestore 필드로 옮기는 작업
- "miya 소개 화면" 추가 (온보딩 대체용으로 차후 고려)
- 실시간 방송 감지(치지직/아프리카TV/유튜브 API 연동)
- Firestore의 `chzzk_streamer_1` 등 테스트용 스트리머 문서 정리 (콘솔에서 수동 삭제 가능, 코드 변경 불필요)
- 테마 구매 기능 추가

## 변경 사항

### 1. 진입 플로우 (`MainActivity.kt`)
- 로그인 게이트는 그대로 유지 (`auth.currentUser == null` → LoginScreen)
- 로그인 성공 후 `users/{uid}`의 `followedArtistIds` 유무로 "onboarding" vs "home"을 분기하던 로직 제거
- 로그인 성공 → 항상 HomeScreen으로 이동

### 2. UI
- `ui/onboarding/` 디렉토리 전체(OnboardingScreen, 관련 ViewModel, 검색/필터 로직) 삭제
- 네비게이션 그래프에서 onboarding 라우트 제거
- `HomeScreen.kt`: `HorizontalPager` + `followedArtists` 리스트 렌더링 제거. 단일 `Artist`(miya) 데이터를 직접 표시하는 구조로 변경

### 3. Repository (`ArtistRepositoryImpl.kt`)
- `followedArtistIds` 읽기/쓰기 로직(`setFollowed()` 등) 제거
- `streamers/nemuria_miya` 문서 하나만 구독하는 형태로 단순화 (예: `getMiyaArtist(): Flow<Artist>`)
- `purchasedVoiceIds` 등 uid 기반 구매 관련 로직은 변경 없이 그대로 유지

### 4. ViewModel (`HomeViewModel.kt`)
- `when (artist.id) { "nemuria_miya" -> ...; "chzzk_streamer_1" -> ...; else -> ... }` 형태의 스트리머 분기 제거
- 온라인 상태 체크(`artist.id == "nemuria_miya"`), 생일/기념일 등 miya 고유의 값으로 직접 대체 (날짜 자체는 이번 스코프에서 하드코딩 그대로 유지, Firestore 이관은 별도 작업)

### 5. ThemeManager (`ThemeManager.kt`)
- `observeStreamerTheme(streamerId: String)` → 파라미터 제거, 항상 `nemuria_miya` 테마 문서만 구독하도록 변경

### 6. 변경하지 않는 것
- Google 로그인 전체 플로우 (`LoginScreen`, `AuthRepositoryImpl`)
- `AlarmEntity`, `DDayEntity` 등 로컬 Room DB 구조
- `StreamSchedule` (원래도 스트리머 ID 필드가 없었음)
- Firestore `streamers` 컬렉션 스키마 자체 (컬렉션 구조는 유지, 코드에서 항상 `nemuria_miya` 문서만 참조하도록 좁힘)

## 테스트 범위
- 로그인 → HomeScreen 직행 플로우 수동 확인
- HomeScreen이 miya 데이터만으로 정상 렌더링되는지 확인 (팔로우 안 한 상태에서도 정상 표시)
- 기존 알람/D-Day 기능이 이번 변경으로 영향받지 않는지 회귀 확인
- Shop/보이스 구매 로직이 이번 변경으로 영향받지 않는지 회귀 확인

## 리스크 / 참고
- `followedArtistIds` 필드를 참조하는 다른 코드가 남아있지 않은지 전수 검색 필요 (Repository, ViewModel, MainActivity 외에 추가로 있을 수 있음)
- 기존 사용자 중 Firestore에 `followedArtistIds`가 비어있거나 여러 개 들어있는 경우가 있을 수 있으나, 이 필드를 더 이상 읽지 않게 되므로 마이그레이션 스크립트는 불필요
