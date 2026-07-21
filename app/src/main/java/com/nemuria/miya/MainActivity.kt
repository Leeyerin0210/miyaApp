package com.nemuria.miya

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import com.nemuria.miya.ui.alarm.AlarmScreen
import com.nemuria.miya.ui.components.MiyaBottomNavigationBar
import com.nemuria.miya.ui.home.HomeScreen
import com.nemuria.miya.ui.onboarding.CoachMarkOverlay
import com.nemuria.miya.ui.onboarding.FirstAlarmCtaScreen
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.onboarding.next
import com.nemuria.miya.ui.permission.AlarmPermissionDialog
import com.nemuria.miya.ui.schedule.ScheduleScreen
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var themeManager: ThemeManager

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val currentLightColors by themeManager.currentLightColors.collectAsState()
            val currentDarkColors by themeManager.currentDarkColors.collectAsState()
            val currentFontType by themeManager.currentFontType.collectAsState()
            val colors = MiyaTheme.colors

            MiyaTheme(
                lightColors = currentLightColors,
                darkColors = currentDarkColors,
                fontType = currentFontType,
            ) {
                val colors = MiyaTheme.colors
                val auth = com.google.firebase.auth.FirebaseAuth
                    .getInstance()
                val startDestination = if (auth.currentUser != null) "home" else "login"
                var currentScreen by remember { mutableStateOf(startDestination) }
                var isEditingAlarm by remember { mutableStateOf(false) }
                var alarmBackTrigger by remember { mutableIntStateOf(0) }
                var alarmStartEditingTrigger by remember { mutableIntStateOf(0) }

                // 홈 화면 진입(최초 로그인 상태 또는 로그인 성공 직후) 시 원격 적용 테마 동기화
                LaunchedEffect(currentScreen) {
                    if (currentScreen == "home") themeManager.syncAppliedThemeFromRemote()
                }

                val prefs = remember { getSharedPreferences("miya_prefs", Context.MODE_PRIVATE) }
                // 기존 permission_dialog_shown 플래그를 쓰던 유저는 온보딩을 다시 보지 않는다.
                val onboardingAlreadyDone = remember {
                    prefs.getBoolean("onboarding_completed", false) ||
                        prefs.getBoolean("permission_dialog_shown", false)
                }
                fun completeOnboarding() {
                    prefs.edit().putBoolean("onboarding_completed", true).apply()
                }

                // 1~3단계: 홈/알람 탭에 붙는 코치마크 가이드 투어
                var onboardingStep by remember {
                    mutableStateOf(
                        if (startDestination == "home" && !onboardingAlreadyDone) {
                            OnboardingStep.HomeIntro
                        } else {
                            null
                        },
                    )
                }
                var coachMarkTargetBounds by remember { mutableStateOf<Rect?>(null) }
                LaunchedEffect(onboardingStep) { coachMarkTargetBounds = null }

                // 구글/이메일 로그인 성공 시 공통으로 실행 — 홈 이동 + (최초라면) 온보딩 투어 시작
                fun handleLoginSuccess() {
                    currentScreen = "home"
                    if (!onboardingAlreadyDone) {
                        onboardingStep = OnboardingStep.HomeIntro
                    }
                }

                // 4단계: 권한 안내 (기존 AlarmPermissionDialog 재사용)
                var showPermissionDialog by remember { mutableStateOf(false) }

                // 5단계: 첫 알람 만들기 CTA
                var showFirstAlarmCta by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background),
                ) {
                    // 1. 메인 콘텐츠 레이어
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(500)) + scaleIn(initialScale = 0.95f))
                                .togetherWith(fadeOut(animationSpec = tween(400)))
                        },
                        label = "screen_transition",
                    ) { screen ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (screen) {
                                "home" -> {
                                    HomeScreen(
                                        onNavigate = { currentScreen = it },
                                        themeManager = themeManager,
                                        onboardingStep = onboardingStep,
                                        onOnboardingTargetPositioned = { coachMarkTargetBounds = it },
                                    )
                                }

                                "schedule" -> {
                                    ScheduleScreen(onBack = { currentScreen = "home" })
                                }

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

                                "alarm" -> {
                                    AlarmScreen(
                                        onEditingStateChange = { isEditingAlarm = it },
                                        onNavigate = { currentScreen = it },
                                        backTrigger = alarmBackTrigger,
                                        startEditingTrigger = alarmStartEditingTrigger,
                                        onboardingStep = onboardingStep,
                                        onOnboardingTargetPositioned = { coachMarkTargetBounds = it },
                                    )
                                }

                                "gallery" -> {
                                    com.nemuria.miya.ui.shop.ShopScreen()
                                }

                                "profile" -> {
                                    com.nemuria.miya.ui.profile.ProfileScreen(
                                        onBack = { currentScreen = "alarm" },
                                    )
                                }
                            }
                        }
                    }

                    // 2. 하단 고정 내비게이션 바
                    if (!isEditingAlarm && currentScreen != "login" && currentScreen != "email_auth") {
                        MiyaBottomNavigationBar(
                            currentScreen = currentScreen,
                            onNavigate = { currentScreen = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }

                    // 3. 온보딩 1~3단계: 코치마크 가이드 투어 (레이어 최상단)
                    val activeOnboardingStep = onboardingStep
                    if (activeOnboardingStep != null) {
                        CoachMarkOverlay(
                            targetBounds = coachMarkTargetBounds,
                            headline = activeOnboardingStep.headline,
                            subcopy = activeOnboardingStep.subcopy,
                            primaryButtonText = activeOnboardingStep.primaryButtonText,
                            onPrimaryClick = {
                                val next = activeOnboardingStep.next()
                                if (activeOnboardingStep == OnboardingStep.HomeBroadcast) {
                                    currentScreen = "alarm"
                                }
                                onboardingStep = next
                                if (next == null) showPermissionDialog = true
                            },
                            onSkip = {
                                onboardingStep = null
                                showPermissionDialog = true
                            },
                        )
                    }

                    // 4. 온보딩 4단계: 권한 안내 다이얼로그
                    // 시스템 설정에서 돌아오면(onResume) 다이얼로그 자동 닫고 5단계로 진행
                    if (showPermissionDialog) {
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    showPermissionDialog = false
                                    showFirstAlarmCta = true
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }

                        AlarmPermissionDialog(
                            onDismiss = {
                                showPermissionDialog = false
                                showFirstAlarmCta = true
                            },
                        )
                    }

                    // 5. 온보딩 5단계: 첫 알람 만들기 CTA
                    if (showFirstAlarmCta) {
                        FirstAlarmCtaScreen(
                            onCreateFirstAlarm = {
                                showFirstAlarmCta = false
                                completeOnboarding()
                                currentScreen = "alarm"
                                alarmStartEditingTrigger += 1
                            },
                            onSkip = {
                                showFirstAlarmCta = false
                                completeOnboarding()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 화면이 보일 때 실시간 리스너 등록 (이미 등록됐으면 내부에서 중복 제거)
        themeManager.observeAppliedTheme()
    }

    override fun onStop() {
        super.onStop()
        // 화면이 사라질 때 리스너 해제 (Firestore 연결 및 배터리 최적화)
        themeManager.stopObserveTheme()
    }
}
