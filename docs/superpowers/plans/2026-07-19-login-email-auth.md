# 로그인 화면 리디자인 + 이메일 인증 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 기존 구글 로그인만 있던 `LoginScreen`에 테마 캐릭터 이미지와 "이메일로 로그인" 버튼을 추가하고, 이메일/비밀번호 로그인·회원가입·비밀번호 재설정이 실제로 동작하는 신규 `EmailAuthScreen`을 만든다.

**Architecture:** Kotlin + Jetpack Compose(MVVM) + Hilt DI + Firebase Auth. 기존 `AuthRepository`/`AuthRepositoryImpl`(현재 구글 로그인 전용)에 이메일/비밀번호 3개 메서드를 추가하고, `EmailAuthViewModel`이 이를 감싸며, `EmailAuthScreen`이 로그인/회원가입/비밀번호 재설정 3가지 모드를 하나의 화면 안에서 토글한다(`AlarmScreen`이 `AlarmEditPage`를 내부 상태로 토글하는 기존 패턴과 동일). `LoginScreen`은 `ThemeManager.currentMainImageUrl`을 재사용해 캐릭터 이미지를 표시한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Firebase Auth(Email/Password), Coil(`AsyncImage`)

## Global Constraints

- ⚠️ **외부 사전 조건**: Firebase 콘솔 → Authentication → Sign-in method에서 이메일/비밀번호 제공자를 사용자가 직접 켜야 한다. 코드로 대신할 수 없다. 이 플랜의 모든 태스크는 콘솔 설정 여부와 무관하게 컴파일·빌드되도록 작성되어 있고, 실제 인증 성공 여부 확인은 콘솔 설정 후 사용자가 수동으로 한다.
- 이 저장소엔 Compose UI 및 Firebase 연동 코드에 대한 실질 유닛/계측 테스트가 없다. 각 태스크 종료 시 `./gradlew :app:compileDebugKotlin` 컴파일 성공으로 검증을 대체한다(기존 `2026-07-13-broadcast-voice-alarm.md` 플랜에서 확립된 것과 동일한 관행).
- 에러 메시지는 Firebase 예외의 `message`를 가공 없이 그대로 표시한다(기존 `LoginViewModel`이 구글 로그인 실패 시 `it.message ?: "Unknown error occurred"`를 그대로 쓰는 것과 동일). 별도의 한국어 매핑이나 클라이언트 사이드 이메일 형식/비밀번호 길이 사전 검증은 추가하지 않는다.
- 기존 파일별 코드 스타일(4-space indent)을 각 파일 기존 스타일대로 유지한다.
- 각 태스크 경계에서 프로젝트가 컴파일되어야 한다(빌드가 깨진 채 커밋 금지).

---

### Task 1: `AuthRepository` / `AuthRepositoryImpl`에 이메일 인증 메서드 추가

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/repository/AuthRepository.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/AuthRepositoryImpl.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `AuthRepository.signInWithEmail(email: String, password: String): Result<FirebaseUser>`, `AuthRepository.signUpWithEmail(email: String, password: String): Result<FirebaseUser>`, `AuthRepository.sendPasswordResetEmail(email: String): Result<Unit>` — Task 3(`EmailAuthViewModel`)이 그대로 호출한다.

- [x] **Step 1: `AuthRepository.kt` 인터페이스에 메서드 3개 추가**

`app/src/main/java/com/nemuria/miya/domain/repository/AuthRepository.kt`를 아래로 교체:

```kotlin
package com.nemuria.miya.domain.repository

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<FirebaseUser?>
    suspend fun signInWithGoogle(context: Context): Result<FirebaseUser>
    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun sendPasswordResetEmail(email: String): Result<Unit>
    suspend fun signOut()
}
```

- [x] **Step 2: `AuthRepositoryImpl.kt`에 구현 추가**

`AuthRepositoryImpl.kt`의 `override suspend fun signOut() { firebaseAuth.signOut() }` 바로 앞에 아래 3개 메서드를 추가:

```kotlin
    override suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val authResult = firebaseAuth.signInWithEmailAndPassword(email, password).await()
            authResult.user?.let { Result.success(it) }
                ?: Result.failure(Exception("Firebase Sign-In failed: Null user"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val authResult = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
            val user = authResult.user
                ?: return Result.failure(Exception("Firebase Sign-Up failed: Null user"))
            try {
                val userData = hashMapOf(
                    "displayName" to (user.displayName ?: "User"),
                    "email" to (user.email ?: ""),
                    "photoUrl" to (user.photoUrl?.toString() ?: ""),
                )
                firestore.collection("users").document(user.uid)
                    .set(userData, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                // DB 저장에 예기치 않게 실패해도 계정 생성 자체는 성공한 것으로 간주합니다.
            }
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            firebaseAuth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

```

(이 파일은 이미 `FirebaseAuth`, `SetOptions`, `await` 등을 import하고 있으므로 추가 import는 필요 없다 — `signInWithGoogle`이 이미 같은 심볼들을 쓰고 있음을 확인할 것.)

- [x] **Step 3: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [x] **Step 4: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/domain/repository/AuthRepository.kt app/src/main/java/com/nemuria/miya/data/repository/AuthRepositoryImpl.kt
git commit -m "feat: AuthRepository에 이메일/비밀번호 로그인·회원가입·재설정 메서드 추가"
```

---

### Task 2: 이메일 인증 관련 문자열 리소스 추가

**Files:**
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: 없음
- Produces: `R.string.login_button_email`, `R.string.email_auth_login_title`, `R.string.email_auth_signup_title`, `R.string.email_auth_reset_title`, `R.string.email_hint`, `R.string.password_hint`, `R.string.email_auth_login_button`, `R.string.email_auth_signup_button`, `R.string.email_auth_reset_button`, `R.string.email_auth_forgot_password`, `R.string.email_auth_go_to_signup`, `R.string.email_auth_go_to_login`, `R.string.email_auth_back_to_login`, `R.string.email_auth_reset_sent` — Task 4(`EmailAuthScreen`)와 Task 5(`LoginScreen`)가 그대로 참조한다.

- [x] **Step 1: 문자열 추가**

`app/src/main/res/values/strings.xml`을 아래로 교체:

```xml
<resources>
    <string name="app_name">miya</string>
    <!-- TODO: Google Cloud Console에서 발급받은 Web Client ID를 입력하세요 -->
    <string name="google_web_client_id">40295201716-3t9p5np64mr2lm0phtuq1p98eokvonlr.apps.googleusercontent.com</string>
    <string name="login_title">Miya 계정 로그인</string>
    <string name="login_subtitle">구글 계정으로 로그인하여 아티스트와 함께하는 하루를 시작하세요.</string>
    <string name="login_button_google">Google 계정으로 계속하기</string>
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
</resources>
```

- [x] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add app/src/main/res/values/strings.xml
git commit -m "feat: 이메일 로그인/회원가입/비밀번호 재설정 문자열 리소스 추가"
```

---

### Task 3: `EmailAuthViewModel`

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/login/EmailAuthViewModel.kt`

**Interfaces:**
- Consumes: `AuthRepository.signInWithEmail/signUpWithEmail/sendPasswordResetEmail` (Task 1)
- Produces: `sealed interface EmailAuthState { Idle, Loading, Success, PasswordResetSent, Error(message: String) }`, `class EmailAuthViewModel { val uiState: StateFlow<EmailAuthState>; fun signIn(email, password); fun signUp(email, password); fun sendPasswordReset(email); fun resetState() }` — Task 4(`EmailAuthScreen`)가 그대로 사용한다.

- [x] **Step 1: 파일 작성**

`app/src/main/java/com/nemuria/miya/ui/login/EmailAuthViewModel.kt` (신규 파일):

```kotlin
package com.nemuria.miya.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface EmailAuthState {
    object Idle : EmailAuthState
    object Loading : EmailAuthState
    object Success : EmailAuthState
    object PasswordResetSent : EmailAuthState
    data class Error(val message: String) : EmailAuthState
}

@HiltViewModel
class EmailAuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<EmailAuthState>(EmailAuthState.Idle)
    val uiState: StateFlow<EmailAuthState> = _uiState.asStateFlow()

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.signInWithEmail(email, password)
                .onSuccess { _uiState.value = EmailAuthState.Success }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    fun signUp(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.signUpWithEmail(email, password)
                .onSuccess { _uiState.value = EmailAuthState.Success }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            _uiState.value = EmailAuthState.Loading
            authRepository.sendPasswordResetEmail(email)
                .onSuccess { _uiState.value = EmailAuthState.PasswordResetSent }
                .onFailure { _uiState.value = EmailAuthState.Error(it.message ?: "Unknown error occurred") }
        }
    }

    /** 로그인/회원가입/비밀번호 재설정 모드를 전환할 때 이전 모드의 잔여 Error/Loading 상태를 지운다. */
    fun resetState() {
        _uiState.value = EmailAuthState.Idle
    }
}
```

- [x] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/login/EmailAuthViewModel.kt
git commit -m "feat: EmailAuthViewModel 추가"
```

---

### Task 4: `EmailAuthScreen` (로그인/회원가입/비밀번호 재설정 3모드 화면)

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/login/EmailAuthScreen.kt`

**Interfaces:**
- Consumes: `EmailAuthViewModel`/`EmailAuthState` (Task 3), 문자열 리소스 (Task 2)
- Produces: `@Composable fun EmailAuthScreen(viewModel: EmailAuthViewModel = hiltViewModel(), onBack: () -> Unit, onLoginSuccess: () -> Unit)` — Task 6(`MainActivity`)이 그대로 호출한다.

- [x] **Step 1: 파일 작성**

`app/src/main/java/com/nemuria/miya/ui/login/EmailAuthScreen.kt` (신규 파일):

```kotlin
package com.nemuria.miya.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.R
import com.nemuria.miya.ui.theme.MiyaTheme

enum class EmailAuthMode { LOGIN, SIGN_UP, RESET_PASSWORD }

@Composable
fun EmailAuthScreen(
    viewModel: EmailAuthViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState) {
        if (uiState is EmailAuthState.Success) {
            onLoginSuccess()
        }
    }

    EmailAuthContent(
        uiState = uiState,
        onBack = onBack,
        onSignIn = { email, password -> viewModel.signIn(email, password) },
        onSignUp = { email, password -> viewModel.signUp(email, password) },
        onSendPasswordReset = { email -> viewModel.sendPasswordReset(email) },
        onModeChanged = { viewModel.resetState() },
    )
}

@Composable
fun EmailAuthContent(
    uiState: EmailAuthState,
    onBack: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit,
    onSendPasswordReset: (String) -> Unit,
    onModeChanged: () -> Unit,
) {
    var mode by remember { mutableStateOf(EmailAuthMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    fun switchMode(newMode: EmailAuthMode) {
        mode = newMode
        onModeChanged()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiyaTheme.colors.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "뒤로",
                    tint = MiyaTheme.colors.onSurfaceA,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack,
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = when (mode) {
                        EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_title)
                        EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_title)
                        EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MiyaTheme.colors.onSurfaceA,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(modifier = Modifier.height(32.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(id = R.string.email_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                if (mode != EmailAuthMode.RESET_PASSWORD) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(id = R.string.password_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (uiState is EmailAuthState.PasswordResetSent && mode == EmailAuthMode.RESET_PASSWORD) {
                    Text(
                        text = stringResource(id = R.string.email_auth_reset_sent),
                        color = MiyaTheme.colors.primary,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                } else if (uiState is EmailAuthState.Loading) {
                    CircularProgressIndicator(
                        color = MiyaTheme.colors.primary,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    val canSubmit = email.isNotBlank() &&
                        (mode == EmailAuthMode.RESET_PASSWORD || password.isNotBlank())
                    Button(
                        onClick = {
                            when (mode) {
                                EmailAuthMode.LOGIN -> onSignIn(email, password)
                                EmailAuthMode.SIGN_UP -> onSignUp(email, password)
                                EmailAuthMode.RESET_PASSWORD -> onSendPasswordReset(email)
                            }
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MiyaTheme.colors.primary,
                            contentColor = MiyaTheme.colors.background,
                        ),
                    ) {
                        Text(
                            text = when (mode) {
                                EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_button)
                                EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_button)
                                EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_button)
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (uiState is EmailAuthState.Error) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = uiState.message,
                        color = Color.Red,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                when (mode) {
                    EmailAuthMode.LOGIN -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_forgot_password),
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.RESET_PASSWORD) },
                                )
                                .padding(vertical = 6.dp),
                        )
                        Text(
                            text = stringResource(id = R.string.email_auth_go_to_signup),
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.SIGN_UP) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }

                    EmailAuthMode.SIGN_UP -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_go_to_login),
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.LOGIN) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }

                    EmailAuthMode.RESET_PASSWORD -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_back_to_login),
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.LOGIN) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun EmailAuthScreenPreview() {
    MiyaTheme {
        EmailAuthContent(
            uiState = EmailAuthState.Idle,
            onBack = {},
            onSignIn = { _, _ -> },
            onSignUp = { _, _ -> },
            onSendPasswordReset = {},
            onModeChanged = {},
        )
    }
}
```

- [x] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [x] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/login/EmailAuthScreen.kt
git commit -m "feat: EmailAuthScreen 추가 (로그인/회원가입/비밀번호 재설정 3모드)"
```

---

### Task 5: `LoginScreen` — 테마 캐릭터 이미지 + 이메일/구글 로그인 버튼 2개

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/login/LoginScreen.kt`

**Interfaces:**
- Consumes: `ThemeManager.currentMainImageUrl: StateFlow<String?>` (기존, `ThemeManager.kt`), 문자열 리소스 (Task 2)
- Produces: `LoginScreen(viewModel, themeManager: ThemeManager, onLoginSuccess: () -> Unit, onNavigateToEmailAuth: () -> Unit)` — Task 6(`MainActivity`)이 그대로 호출한다.

- [x] **Step 1: import 추가**

`LoginScreen.kt` 상단 import 블록에 추가:

```kotlin
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nemuria.miya.ui.theme.ThemeManager
```

- [x] **Step 2: `LoginScreen` 시그니처 및 본문 교체**

```kotlin
@Composable
fun LoginScreen(
    viewModel: LoginViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onLoginSuccess: () -> Unit,
    onNavigateToEmailAuth: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val mainImageUrl by themeManager.currentMainImageUrl.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(uiState) {
        if (uiState is LoginState.Success) {
            onLoginSuccess()
        }
    }

    LoginScreenContent(
        uiState = uiState,
        mainImageUrl = mainImageUrl,
        onGoogleSignInClick = { viewModel.signInWithGoogle(context) },
        onEmailSignInClick = onNavigateToEmailAuth,
    )
}
```

- [x] **Step 3: `LoginScreenContent` 시그니처 및 이미지 영역 교체**

`LoginScreenContent` 함수 시그니처를 아래로 교체:

```kotlin
@Composable
fun LoginScreenContent(
    uiState: LoginState,
    mainImageUrl: String? = null,
    onGoogleSignInClick: () -> Unit,
    onEmailSignInClick: () -> Unit = {},
) {
```

`// Placeholder for App Logo or Miya Image` 주석부터 시작하는 기존 이미지 자리 `Box` 블록 전체를 아래로 교체:

```kotlin
            if (mainImageUrl != null) {
                AsyncImage(
                    model = mainImageUrl,
                    contentDescription = "Miya",
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                // 캐릭터 이미지 URL이 아직 없을 때(최초 실행, 캐시 없음)의 자리 표시자
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .background(MiyaTheme.colors.surfaceA, shape = RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "M",
                        style = MaterialTheme.typography.displayLarge,
                        fontSize = 64.sp,
                        color = MiyaTheme.colors.primary,
                    )
                }
            }
```

- [x] **Step 4: 버튼 영역에 "이메일로 로그인" 버튼 추가**

`else -> { ... }` 분기(구글 로그인 버튼이 있는 부분)를 아래로 교체:

```kotlin
                else -> {
                    Button(
                        onClick = onEmailSignInClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MiyaTheme.colors.primary,
                            contentColor = MiyaTheme.colors.background,
                        ),
                    ) {
                        Text(
                            text = stringResource(id = R.string.login_button_email),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onGoogleSignInClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MiyaTheme.colors.surfaceB,
                            contentColor = MiyaTheme.colors.onSurfaceB,
                        ),
                    ) {
                        Text(
                            text = stringResource(id = R.string.login_button_google),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (uiState is LoginState.Error) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = uiState.message,
                            color = Color.Red,
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
```

- [x] **Step 5: `@Preview` 함수 업데이트**

`LoginScreenPreview` 함수를 아래로 교체 (새 필수 파라미터 없이 컴파일되도록 `mainImageUrl`/`onEmailSignInClick`만 명시):

```kotlin
@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    MiyaTheme {
        LoginScreenContent(
            uiState = LoginState.Idle,
            mainImageUrl = null,
            onGoogleSignInClick = {},
            onEmailSignInClick = {},
        )
    }
}
```

- [x] **Step 6: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [x] **Step 7: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/login/LoginScreen.kt
git commit -m "feat: LoginScreen에 테마 캐릭터 이미지 + 이메일 로그인 버튼 추가"
```

---

### Task 6: `MainActivity` 배선 — `email_auth` 화면 + 로그인 성공 처리 공용화

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`

**Interfaces:**
- Consumes: `LoginScreen(themeManager, onLoginSuccess, onNavigateToEmailAuth)` (Task 5), `EmailAuthScreen(onBack, onLoginSuccess)` (Task 4)
- Produces: 없음 (최상위 조립 지점)

- [x] **Step 1: `completeOnboarding()` 바로 다음에 `handleLoginSuccess()` 로컬 함수 추가**

아래 기존 블록을:

```kotlin
                fun completeOnboarding() {
                    prefs.edit().putBoolean("onboarding_completed", true).apply()
                }
```

아래로 교체:

```kotlin
                fun completeOnboarding() {
                    prefs.edit().putBoolean("onboarding_completed", true).apply()
                }

                // 구글/이메일 로그인 성공 시 공통으로 실행 — 홈 이동 + (최초라면) 온보딩 투어 시작
                fun handleLoginSuccess() {
                    currentScreen = "home"
                    if (!onboardingAlreadyDone) {
                        onboardingStep = OnboardingStep.HomeIntro
                    }
                }
```

- [x] **Step 2: `"login"` 분기 교체**

아래 블록을:

```kotlin
                                "login" -> {
                                    com.nemuria.miya.ui.login.LoginScreen(
                                        onLoginSuccess = {
                                            currentScreen = "home"
                                            if (!onboardingAlreadyDone) {
                                                onboardingStep = OnboardingStep.HomeIntro
                                            }
                                        },
                                    )
                                }
```

아래로 교체:

```kotlin
                                "login" -> {
                                    com.nemuria.miya.ui.login.LoginScreen(
                                        themeManager = themeManager,
                                        onLoginSuccess = { handleLoginSuccess() },
                                        onNavigateToEmailAuth = { currentScreen = "email_auth" },
                                    )
                                }

                                "email_auth" -> {
                                    com.nemuria.miya.ui.login.EmailAuthScreen(
                                        onBack = { currentScreen = "login" },
                                        onLoginSuccess = { handleLoginSuccess() },
                                    )
                                }
```

- [x] **Step 3: 하단 내비게이션 바 숨김 조건에 `email_auth` 추가**

아래 블록을:

```kotlin
                    // 2. 하단 고정 내비게이션 바
                    if (!isEditingAlarm && currentScreen != "login") {
```

아래로 교체:

```kotlin
                    // 2. 하단 고정 내비게이션 바
                    if (!isEditingAlarm && currentScreen != "login" && currentScreen != "email_auth") {
```

- [x] **Step 4: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 수동 시나리오 검증**

Firebase 콘솔에서 이메일/비밀번호 제공자를 켠 뒤, 에뮬레이터/기기에서 확인:

| 단계 | 조작 | 기대 결과 |
|---|---|---|
| 1 | 로그아웃 상태로 앱 실행 | 로그인 화면에 캐릭터 이미지(또는 최초 실행 시 "M" 플레이스홀더) + "이메일로 로그인"/"Google로 로그인" 버튼 2개 표시 |
| 2 | "이메일로 로그인" 탭 | 이메일 인증 화면(로그인 모드)으로 이동, 하단 내비게이션 바 안 보임 |
| 3 | "계정이 없으신가요? 회원가입" 탭 → 이메일/비밀번호 입력 → "계정 만들기" | 계정 생성 후 자동 로그인되어 홈 화면으로 이동, 온보딩 투어(1단계) 시작 |
| 4 | 로그아웃 후 같은 이메일/비밀번호로 "로그인" | 홈 화면으로 이동 (이미 온보딩 완료 상태라 투어 재등장 안 함) |
| 5 | 로그인 화면 → "이메일로 로그인" → "비밀번호를 잊으셨나요?" → 이메일 입력 → "재설정 메일 보내기" | 안내 문구("입력하신 이메일로 재설정 링크를 보냈어요") 표시, 실제 메일함에 재설정 메일 도착 확인 |
| 6 | 뒤로가기 아이콘 탭 (이메일 인증 화면 아무 모드에서나) | 로그인 화면으로 복귀 |
| 7 | 잘못된 비밀번호로 로그인 시도 | Firebase 에러 메시지가 화면에 표시됨(가공 없이 원문) |

Expected: 표의 모든 행이 설명대로 동작

- [x] **Step 6: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/MainActivity.kt
git commit -m "feat: MainActivity에 이메일 인증 화면 배선 + 로그인 성공 처리 공용화"
```

---

## Self-Review 메모

- **스펙 커버리지**: `2026-07-19-login-email-auth-design.md`의 메인 로그인 화면 구조(이미지+버튼2개) → Task 5. `EmailAuthScreen` 3모드 → Task 4. `AuthRepository` 확장 → Task 1. 문자열 → Task 2. `EmailAuthViewModel` → Task 3. `MainActivity` 배선(공용 로그인 성공 처리 포함) → Task 6. 외부 사전 조건(Firebase 콘솔) → Global Constraints에 명시하고 Task 6의 수동 시나리오에서 전제로 안내.
- **타입 일관성**: `EmailAuthState`(Task 3) → `EmailAuthScreen`/`EmailAuthContent`(Task 4)에서 동일한 4+1개 값 그대로 사용. `LoginScreen`/`EmailAuthScreen`의 `onLoginSuccess`/`onBack`/`onNavigateToEmailAuth` 콜백 시그니처가 Task 6의 `MainActivity` 호출부와 정확히 일치.
- **플레이스홀더 스캔**: 없음 — 모든 스텝에 실제 코드/명령어가 포함되어 있다.
