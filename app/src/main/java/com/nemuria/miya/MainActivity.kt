package com.nemuria.miya

import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import com.nemuria.miya.data.repository.ChzzkLoginRepository
import com.nemuria.miya.domain.model.LoginCallback
import com.nemuria.miya.domain.model.LoginLink
import com.nemuria.miya.ui.alarm.AlarmScreen
import com.nemuria.miya.ui.auth.SignInGate
import com.nemuria.miya.ui.components.MiyaBottomNavigationBar
import com.nemuria.miya.ui.home.HomeScreen
import com.nemuria.miya.ui.onboarding.CoachMarkOverlay
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.onboarding.next
import androidx.compose.ui.platform.LocalContext
import com.nemuria.miya.ui.permission.AlarmPermissionGate
import com.nemuria.miya.ui.permission.readAlarmPermissionState
import com.nemuria.miya.ui.permission.shouldShowPermissionGate
import com.nemuria.miya.ui.schedule.ScheduleScreen
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var themeManager: ThemeManager

    @Inject
    lateinit var appSettingsRepository: com.nemuria.miya.domain.repository.AppSettingsRepository

    @Inject
    lateinit var videoRepository: com.nemuria.miya.domain.repository.VideoRepository

    @Inject
    lateinit var alarmRepository: com.nemuria.miya.domain.repository.AlarmRepository

    @Inject
    lateinit var authRepository: com.nemuria.miya.domain.repository.AuthRepository

    @Inject
    lateinit var chzzkLoginRepository: ChzzkLoginRepository

    /** 치지직 로그인 콜백을 받았다. 설정 > 계정을 열어 결과를 보여 준다. */
    private var openAccountRequested by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 화면 회전 등으로 다시 만들어질 때는 같은 인텐트가 또 온다. 이미 처리했다.
        if (savedInstanceState == null) handleLoginCallback(intent)

        // 미야가 고친 영상 초점을 앱을 열 때마다 기기에 맞춘다.
        //
        // 목록 흐름이 초점을 맞춰 주지만 그 목록을 읽는 화면은 알람 편집의 영상
        // 탭 하나뿐이라, 그 화면을 지나지 않으면 옛 초점으로 계속 울렸다.
        // STARTED마다 도는 이유는 앱이 뜬 채로 두었다 돌아오는 경우 때문이다 —
        // onCreate만으로는 그때 다시 돌지 않는다.
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                videoRepository.syncDownloadedFocus()
                pruneVideos()
            }
        }
        setContent {
            val primaryLightHex by themeManager.currentPrimaryLightHex.collectAsState()
            val primaryDarkHex by themeManager.currentPrimaryDarkHex.collectAsState()
            val currentFontFamily by themeManager.currentFontFamily.collectAsState()

            // 설정 화면의 다크 모드 스위치. 아직 아무도 건드리지 않았으면 null이라
            // MiyaTheme이 시스템 설정을 따른다.
            //
            // remember로 감싸지 않으면 리컴포지션마다 새 Flow를 만들어 구독을 다시 걸고,
            // 그 방출이 또 리컴포지션을 부르는 고리가 생긴다. 화면이 영영 그려지지 않는다.
            val settingsFlow = remember { appSettingsRepository.getSettings() }
            val appSettings by settingsFlow
                .collectAsState(initial = com.nemuria.miya.domain.model.AppSettings())

            MiyaTheme(
                primaryLightHex = primaryLightHex,
                primaryDarkHex = primaryDarkHex,
                fontFamily = currentFontFamily,
                darkModeOverride = appSettings.darkMode,
            ) {
                val colors = MiyaTheme.colors
                // 폴더블을 접고 펴면(회전·다크 모드 전환도) 액티비티가 다시 만들어진다.
                // remember로만 들고 있으면 그때마다 홈으로 돌아가므로 저장해 둔다.
                var currentScreen by rememberSaveable { mutableStateOf("home") }
                var isEditingAlarm by remember { mutableStateOf(false) }
                var alarmBackTrigger by remember { mutableIntStateOf(0) }
                var alarmStartEditingTrigger by remember { mutableIntStateOf(0) }
                // 갤러리에서 "이 목소리로 알람"을 눌렀을 때 넘겨줄 목소리
                var alarmStartEditingVoiceId by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(openAccountRequested) {
                    if (openAccountRequested) currentScreen = "profile"
                }

                // 홈 화면에 들어올 때 원격 적용 테마 동기화
                LaunchedEffect(currentScreen) {
                    if (currentScreen == "home") themeManager.syncAppliedTheme()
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
                        if (onboardingAlreadyDone) null else OnboardingStep.HomeIntro,
                    )
                }
                var coachMarkTargetBounds by remember { mutableStateOf<Rect?>(null) }
                LaunchedEffect(onboardingStep) { coachMarkTargetBounds = null }

                // 세션을 만든다. 로그인이 아니라 보안 규칙을 통과하기 위한 익명 세션이다
                // (AuthRepository 주석 참고). 두 번째 실행부터는 저장된 세션이 즉시
                // 돌아오므로 게이트가 눈에 띄지 않는다.
                var sessionReady by remember { mutableStateOf(false) }
                var sessionFailed by remember { mutableStateOf(false) }
                var signInAttempt by remember { mutableIntStateOf(0) }
                LaunchedEffect(signInAttempt) {
                    sessionFailed = false
                    authRepository.ensureSignedIn()
                        .onSuccess { sessionReady = true }
                        .onFailure { sessionFailed = true }
                }

                // 권한 게이트용 상태. 게이트 자신이 ON_RESUME마다 다시 읽고,
                // 모두 허용되면 여기로 알려 게이트를 걷는다.
                val context = LocalContext.current
                var permissionState by remember { mutableStateOf(readAlarmPermissionState(context)) }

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

                                "notice" -> {
                                    com.nemuria.miya.ui.notice.NoticeScreen(
                                        onBack = { currentScreen = "home" },
                                    )
                                }

                                "alarm" -> {
                                    AlarmScreen(
                                        onEditingStateChange = { isEditingAlarm = it },
                                        onNavigate = { currentScreen = it },
                                        backTrigger = alarmBackTrigger,
                                        startEditingTrigger = alarmStartEditingTrigger,
                                        startEditingVoiceId = alarmStartEditingVoiceId,
                                        onboardingStep = onboardingStep,
                                        onOnboardingTargetPositioned = { coachMarkTargetBounds = it },
                                    )
                                }

                                "gallery" -> {
                                    com.nemuria.miya.ui.shop.ShopScreen(
                                        // 미리듣던 목소리로 바로 새 알람 편집 화면을 연다.
                                        // 뒤로가기는 갤러리가 아니라 알람 목록으로 간다.
                                        onCreateAlarmWithVoice = { voiceId ->
                                            alarmStartEditingVoiceId = voiceId
                                            alarmStartEditingTrigger++
                                            currentScreen = "alarm"
                                        },
                                    )
                                }

                                "profile" -> {
                                    com.nemuria.miya.ui.settings.SettingsHost(
                                        onNavigateToThemes = { currentScreen = "gallery" },
                                        openAccount = openAccountRequested,
                                        onAccountOpened = { openAccountRequested = false },
                                    )
                                }
                            }
                        }
                    }

                    // 2. 하단 고정 내비게이션 바
                    if (!isEditingAlarm) {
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
                                if (next == null) completeOnboarding()
                            },
                            onSkip = {
                                onboardingStep = null
                                completeOnboarding()
                            },
                        )
                    }

                    // 4. 권한 게이트 (최상단) — 알람 권한이 모두 허용될 때까지 앱 본체를 덮는다.
                    // 온보딩 완료 여부와 무관하게, 권한 상태에서 직접 파생된다.
                    if (shouldShowPermissionGate(permissionState)) {
                        AlarmPermissionGate(
                            onAllGranted = { permissionState = readAlarmPermissionState(context) },
                        )
                    }

                    // 새 버전 안내. 세션이 있어야 서버 버전을 읽을 수 있다.
                    com.nemuria.miya.ui.update.AppUpdatePrompt(enabled = sessionReady)

                    // 구독이 끝나 일부 알람이 대체 알람음으로 울리게 됐으면 한 번 알린다.
                    com.nemuria.miya.ui.alarm.LockedAlarmNoticePrompt(enabled = sessionReady)

                    // 5. 세션 게이트 (가장 위) — 세션이 없으면 테마도 목소리도 한 줄
                    // 읽지 못한다. 권한 게이트보다 먼저 치워야 할 벽이라 위에 둔다.
                    if (!sessionReady) {
                        SignInGate(failed = sessionFailed, onRetry = { signInAttempt++ })
                    }
                }
            }
        }
    }

    /**
     * 받아 둔 영상을 설정한 한도 안으로 줄인다.
     *
     * 영상은 한 편이 최대 20MB인데 지우는 길이 없어 고를 때마다 쌓이기만 했다.
     * 한도를 넘으면 오래 안 쓴 것부터 지운다 — 알람이 쓰는 영상은 빼고 고르므로
     * 여기서 지운 것 때문에 알람이 기본음으로 바뀌는 일은 없다.
     *
     * 알람이 울리는 길목이 아니라 앱을 여는 길목에서 한다. 알람 직전에 파일을
     * 건드리면 그때 실패가 알람 실패로 이어진다.
     */
    private suspend fun pruneVideos() {
        runCatching {
            val limitMb = appSettingsRepository.getSettingsOnce().videoLimitMb
            val inUse = alarmRepository.getAllAlarms().first()
                .mapNotNull { it.videoId }
                .toSet()
            videoRepository.pruneToLimit(inUse, limitMb)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLoginCallback(intent)
    }

    /**
     * `miya://auth` 콜백이면 로그인을 앱 스코프에서 마무리하고 계정 화면을 연다.
     *
     * 최근 앱 목록에서 다시 열면 처음 인텐트가 그대로 온다. 그 티켓은 이미 썼으므로 무시한다.
     */
    private fun handleLoginCallback(intent: Intent?) {
        if (intent == null || intent.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val data = intent.dataString ?: return
        val callback = LoginLink.parseCallback(data)
        if (callback == LoginCallback.NotOurs) return
        // 같은 인텐트를 다시 읽어도 처리하지 않게 비운다.
        setIntent(Intent(intent).setData(null))
        // 우리가 시작하지 않은 로그인의 콜백이면 화면도 옮기지 않는다.
        if (chzzkLoginRepository.onCallback(callback)) openAccountRequested = true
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
