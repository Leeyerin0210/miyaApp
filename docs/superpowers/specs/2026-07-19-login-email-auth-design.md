# 로그인 화면 리디자인 + 이메일 로그인/회원가입/비밀번호 재설정 설계

날짜: 2026-07-19
범위: 로그인 화면 레이아웃 개편 + 이메일/비밀번호 인증(로그인/회원가입/비밀번호 재설정) 신규 추가

## 배경

기존 `LoginScreen`은 구글 로그인 버튼 하나만 있는 상태로, "M" 텍스트 플레이스홀더 박스를 로고 자리로 쓰고 있었다.
이번 작업에서 실제 테마 캐릭터 이미지를 넣고, 구글 로그인 외에 이메일/비밀번호로도 로그인·회원가입할 수 있게
확장한다. 이메일/비밀번호 인증은 이 저장소에 전혀 없던 기능이라 `AuthRepository`부터 새로 추가해야 한다.

## ⚠️ 외부 사전 조건 (코드로 대신할 수 없음)

Firebase 콘솔 → Authentication → Sign-in method에서 **이메일/비밀번호 제공자**를 직접 켜야 한다.
꺼져 있으면 로그인/회원가입/비밀번호 재설정 호출이 전부 Firebase 에러로 실패한다. 이 스펙과 이어지는
구현 계획은 "이미 켜져 있다"고 가정하지 않고, 콘솔 설정이 안 된 상태에서도 앱이 컴파일·실행되도록 만들되,
실제 인증 성공 여부는 사용자가 콘솔을 켠 뒤 직접 확인해야 한다.

## 확정 사항 (Q&A)

- 이메일 로그인 버튼 수준: 실제로 동작하는 이메일/비밀번호 로그인 (플레이스홀더 아님).
- 회원가입 플로우도 함께 만든다 (이메일 로그인 계정은 이번에 처음 생기므로 필수).
- 비밀번호 찾기(재설정)도 함께 만든다 (Firebase 비밀번호 재설정 메일 발송 사용).
- 메인 로그인 화면 구조: 이미지 + "이메일로 로그인" 버튼 + "Google로 로그인" 버튼 (2개 버튼만,
  이메일/비밀번호 입력칸은 다음 화면에서).
- 상단 이미지: 기존 테마 캐릭터 이미지(`ThemeManager.currentMainImageUrl`) 재사용. 홈 화면과 같은
  소스라 로그인 전에도 로컬 캐시(SharedPreferences)로 즉시 표시 가능.

## 화면 구성

### 1. `LoginScreen.kt` (기존 파일 수정)

- 상단: `themeManager.currentMainImageUrl`을 `AsyncImage`로 표시(HomeScreen의 히어로 이미지와 동일한
  방식). URL이 아직 없으면(최초 실행, 캐시 없음) 기존처럼 라운드 박스 플레이스홀더 유지.
- 그 아래 기존 타이틀/서브타이틀 텍스트는 유지.
- 버튼 2개, 세로로 나란히:
  1. "이메일로 로그인" — 탭 시 `EmailAuthScreen`으로 이동 (신규 콜백 `onNavigateToEmailAuth`)
  2. "Google로 로그인" — 기존 `onGoogleSignInClick` 그대로
- `LoginScreen` 컴포저블에 `themeManager: ThemeManager` 파라미터 추가 필요 (HomeScreen과 동일하게
  주입받아 `currentMainImageUrl`을 `collectAsState()`로 구독).

### 2. `EmailAuthScreen.kt` (신규 파일)

하나의 화면 안에서 3가지 모드를 전환하는 단일 컴포저블 (별도 화면 3개로 쪼개지 않음 — `AlarmScreen`이
`AlarmEditPage`를 내부 상태로 토글하는 것과 같은 패턴).

```kotlin
enum class EmailAuthMode { LOGIN, SIGN_UP, RESET_PASSWORD }
```

- **LOGIN 모드**: 이메일/비밀번호 입력 필드 + "로그인" 버튼. 하단에 "비밀번호를 잊으셨나요?"
  (→ RESET_PASSWORD 모드로 전환) / "계정이 없으신가요? 회원가입" (→ SIGN_UP 모드로 전환) 링크 2개.
- **SIGN_UP 모드**: 이메일/비밀번호 입력 필드 + "계정 만들기" 버튼. 하단에 "이미 계정이 있으신가요?
  로그인" (→ LOGIN 모드로 전환) 링크.
- **RESET_PASSWORD 모드**: 이메일 입력 필드만 + "재설정 메일 보내기" 버튼. 성공 시 입력 필드를
  안내 문구("입력하신 이메일로 재설정 링크를 보냈어요")로 교체. 하단에 "로그인으로 돌아가기"
  (→ LOGIN 모드로 전환) 링크.
- 상단에 뒤로가기 아이콘 — `onBack` 콜백으로 `LoginScreen`으로 복귀.
- 입력 필드 값은 로컬 `remember { mutableStateOf("") }`로 관리 (기존 `AlarmScreen`의 검색어 입력과
  동일한 패턴 — 필드 2개뿐인 폼이라 ViewModel까지 끌어올릴 필요 없음).
- 클라이언트 사이드 검증은 최소한만: 이메일/비밀번호 필드가 비어 있으면 버튼 비활성화 또는 눌러도
  아무 일도 없게. 그 외 형식/강도 검증은 Firebase가 반환하는 에러 메시지에 위임(추가 로직 없음).

### 3. `EmailAuthViewModel.kt` (신규 파일)

기존 `LoginViewModel`의 `LoginState`(Idle/Loading/Success/Error)와 같은 모양의 상태를 그대로 재사용
가능하면 재사용하되, RESET_PASSWORD 성공은 "로그인 성공"과 다른 의미이므로 별도 상태 하나를 추가한다:

```kotlin
sealed interface EmailAuthState {
    object Idle : EmailAuthState
    object Loading : EmailAuthState
    object Success : EmailAuthState          // 로그인/회원가입 성공 → 홈으로
    object PasswordResetSent : EmailAuthState // 재설정 메일 발송 성공 → 화면에 안내 문구만 표시, 이동 없음
    data class Error(val message: String) : EmailAuthState
}
```

- `signIn(email, password)`, `signUp(email, password)`, `sendPasswordReset(email)` 3개 함수가
  `AuthRepository`의 신규 메서드를 호출하고 위 상태를 갱신한다.

### 4. `AuthRepository` / `AuthRepositoryImpl` (기존 파일 확장)

인터페이스에 3개 메서드 추가:

```kotlin
suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser>
suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser>
suspend fun sendPasswordResetEmail(email: String): Result<Unit>
```

구현은 기존 `signInWithGoogle`과 동일한 스타일로 Firebase Auth SDK
(`signInWithEmailAndPassword`, `createUserWithEmailAndPassword`, `sendPasswordResetEmail`)를
`Result`로 감싼다.

### 5. `MainActivity.kt` 배선

- 새 `currentScreen` 값 `"email_auth"` 추가:
  ```kotlin
  "email_auth" -> {
      EmailAuthScreen(
          onBack = { currentScreen = "login" },
          onLoginSuccess = { handleLoginSuccess() },
      )
  }
  ```
- 기존 `"login"` 분기의 구글 로그인 성공 처리(홈 이동 + 온보딩 트리거)를 로컬 함수
  `handleLoginSuccess()`로 뽑아서 `"login"`과 `"email_auth"` 양쪽에서 재사용:
  ```kotlin
  fun handleLoginSuccess() {
      currentScreen = "home"
      if (!onboardingAlreadyDone) onboardingStep = OnboardingStep.HomeIntro
  }
  ```
- `"login"` 분기의 `LoginScreen` 호출에 `themeManager = themeManager`와
  `onNavigateToEmailAuth = { currentScreen = "email_auth" }` 파라미터 추가.

## 문자열 리소스 (`strings.xml`에 추가)

```xml
<string name="login_button_email">이메일로 로그인</string>
<string name="email_auth_login_title">로그인</string>
<string name="email_auth_signup_title">회원가입</string>
<string name="email_auth_reset_title">비밀번호 재설정</string>
<string name="email_hint">이메일</string>
<string name="password_hint">비밀번호</string>
<string name="email_auth_login_button">로그인</string>
<string name="email_auth_signup_button">계정 만들기</string>
<string name="email_auth_reset_button">재설정 메일 보내기</string>
<string name="email_auth_forgot_password">비밀번호를 잊으셨나요?</string>
<string name="email_auth_go_to_signup">계정이 없으신가요? 회원가입</string>
<string name="email_auth_go_to_login">이미 계정이 있으신가요? 로그인</string>
<string name="email_auth_back_to_login">로그인으로 돌아가기</string>
<string name="email_auth_reset_sent">입력하신 이메일로 재설정 링크를 보냈어요</string>
```

## 테스트 범위

이 저장소는 Compose UI 테스트 인프라가 없다(기존 관행). 검증은:
- 컴파일 성공(`./gradlew :app:compileDebugKotlin`)
- 수동 시나리오 확인 — 단, Firebase 콘솔에서 이메일/비밀번호 제공자를 켠 뒤 실제 기기/에뮬레이터로:
  회원가입 → 자동 로그인 → 로그아웃 → 같은 계정으로 로그인 → 비밀번호 재설정 메일 요청 → 메일함 확인.

## 확정: 에러 메시지 처리

기존 `LoginViewModel`이 구글 로그인 실패 시 `it.message ?: "Unknown error occurred"`를 그대로 표시하는
것과 동일하게, 이메일/비밀번호 관련 에러도 Firebase 예외의 `message`를 가공 없이 그대로 표시한다
(영어 원문 그대로 노출될 수 있음). 별도의 한국어 매핑이나 이메일 형식/비밀번호 길이에 대한 클라이언트
사전 검증은 추가하지 않는다 — 기존 코드베이스 관행을 그대로 따르는 것이고, 필요해지면 별도 작업으로
분리한다(YAGNI).
