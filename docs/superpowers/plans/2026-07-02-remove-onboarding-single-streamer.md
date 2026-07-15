# 온보딩 제거 및 단일 스트리머(miya) 전환 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** miyaApp에서 "여러 스트리머 중 팔로우 대상을 고르는" 온보딩/팔로우 구조를 제거하고, 앱이 항상 miya(`nemuria_miya`) 한 명만을 대상으로 동작하도록 단순화한다. Shop 화면도 같은 다중 스트리머 패턴을 쓰고 있어 함께 걷어내고 빈 플레이스홀더로 남긴다(차후 테마 구매 기능의 선행 작업).

**Architecture:** Kotlin + Jetpack Compose(MVVM) + Hilt DI + Firebase(Auth/Firestore) 안드로이드 앱. `MainActivity`가 문자열 상태(`currentScreen`)로 직접 화면을 전환하는 커스텀 네비게이션을 쓰고 있음(Navigation Compose 미사용). 이 구조를 그대로 따르되, `onboarding`/`auth_check` 상태와 그 하위 화면만 제거한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Firebase Auth/Firestore, Room(SQLite), Coil

## Global Constraints

- 이 저장소는 `app/src/test`, `app/src/androidTest`에 보일러플레이트 예제 테스트만 있고 Home/Onboarding/Shop/Artist 관련 실질적인 유닛 테스트가 없다. 이 계획에서는 TDD의 "실패하는 테스트 작성" 단계 대신, **각 태스크 종료 시 `./gradlew :app:compileDebugKotlin`로 컴파일이 성공하는지 확인**하는 것으로 검증을 대체한다.
- 기존 코드 스타일(4-space indent, trailing comma 없음/있음이 파일마다 혼재하지만 각 파일의 기존 스타일을 그대로 따름)을 유지한다.
- Firestore 스키마(`streamers` 컬렉션, `users/{uid}` 문서)는 변경하지 않는다. 코드에서 참조하는 범위만 좁힌다.
- 로그인(Google OAuth)과 `purchasedVoiceIds` 기반 보이스 구매 로직, `AlarmEntity`/`DDayEntity`, `StreamSchedule`, `AlarmViewModel`의 `getAllArtists()` 사용은 건드리지 않는다.
- 각 태스크가 끝나면 그 상태로 프로젝트가 컴파일되어야 한다(태스크 경계에서 빌드가 깨진 채로 커밋하지 않는다).

---

### Task 1: 온보딩 화면 삭제 및 MainActivity 진입 플로우 단순화

**Files:**
- Delete: `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingScreen.kt`
- Delete: `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`

**Interfaces:**
- Consumes: 없음 (이 태스크는 기존 `HomeScreen(viewModel, themeManager, onNavigateToSchedule)` 시그니처를 그대로 사용 — Task 2에서 변경됨)
- Produces: `MainActivity`의 `currentScreen` 상태값에서 `"onboarding"`, `"auth_check"`가 완전히 사라짐. 로그인된 유저는 앱 시작 시 바로 `"home"`으로 진입.

- [ ] **Step 1: 온보딩 디렉터리 삭제**

`app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingScreen.kt`와 `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingViewModel.kt` 두 파일을 삭제한다.

- [ ] **Step 2: MainActivity.kt를 아래 내용으로 교체**

```kotlin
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
import com.nemuria.miya.ui.alarm.AlarmScreen
import com.nemuria.miya.ui.components.MiyaBottomNavigationBar
import com.nemuria.miya.ui.home.HomeScreen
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

            LaunchedEffect(Unit) {
                themeManager.observeStreamerTheme()
            }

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

                // 최초 설치 시 권한 안내 다이얼로그 표시 여부
                val prefs = remember { getSharedPreferences("miya_prefs", Context.MODE_PRIVATE) }
                var showPermissionDialog by remember {
                    mutableStateOf(!prefs.getBoolean("permission_dialog_shown", false))
                }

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
                                        onNavigateToSchedule = { currentScreen = "schedule" },
                                        themeManager = themeManager,
                                    )
                                }

                                "schedule" -> {
                                    ScheduleScreen(onBack = { currentScreen = "home" })
                                }

                                "login" -> {
                                    com.nemuria.miya.ui.login.LoginScreen(
                                        onLoginSuccess = { currentScreen = "home" },
                                    )
                                }

                                "alarm" -> {
                                    AlarmScreen(
                                        onEditingStateChange = { isEditingAlarm = it },
                                        backTrigger = alarmBackTrigger,
                                    )
                                }

                                "shop" -> {
                                    com.nemuria.miya.ui.shop
                                        .ShopScreen()
                                }

                                "profile" -> {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(text = "Profile Screen (Coming Soon)", color = colors.secondary)
                                    }
                                }
                            }
                        }
                    }

                    // 2. 공중에 떠 있는 플로팅 바텀 바
                    if (!isEditingAlarm && currentScreen != "schedule" && currentScreen != "login") {
                        MiyaBottomNavigationBar(
                            currentScreen = currentScreen,
                            onNavigate = { currentScreen = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }

                    // 3. 최초 실행 시 권한 안내 다이얼로그 (레이어 최상단)
                    // 시스템 설정에서 돌아오면(onResume) 다이얼로그 자동 닫기
                    if (showPermissionDialog) {
                        val lifecycleOwner = LocalLifecycleOwner.current
                        DisposableEffect(lifecycleOwner) {
                            val observer = LifecycleEventObserver { _, event ->
                                if (event == Lifecycle.Event.ON_RESUME) {
                                    showPermissionDialog = false
                                    prefs.edit().putBoolean("permission_dialog_shown", true).apply()
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }

                        AlarmPermissionDialog(
                            onDismiss = {
                                showPermissionDialog = false
                                prefs.edit().putBoolean("permission_dialog_shown", true).apply()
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
        themeManager.observeStreamerTheme()
    }

    override fun onStop() {
        super.onStop()
        // 화면이 사라질 때 리스너 해제 (Firestore 연결 및 배터리 최적화)
        themeManager.stopObserveStreamerTheme()
    }
}
```

이 시점에는 `HomeScreen` 호출부에 `themeManager = themeManager`를 그대로 남겨둔다 (Task 2에서 `HomeScreen` 시그니처가 바뀌면서 이 인자도 함께 제거됨).

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL (경고 없이, onboarding 관련 unresolved reference 없어야 함)

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/MainActivity.kt
git rm app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingScreen.kt
git rm app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingViewModel.kt
git commit -m "refactor: remove onboarding flow, log in goes straight to home"
```

---

### Task 2: Home을 단일 아티스트(miya) 기준으로 단순화

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt:133-137` (HomeScreen 호출부에서 `themeManager` 인자 제거)

**Interfaces:**
- Consumes: `ArtistRepository.getAllArtists(): Flow<List<Artist>>` (Task 4 이전까지는 여전히 `isFollowed` 필드를 가진 `Artist`를 반환하지만 이 태스크에서는 그 필드를 읽지 않음)
- Produces: `HomeUiState(vtuberName, artistImageUrl, daysSinceMeeting, upcomingAnniversary, daysToAnniversary, isStreamOnline)` — `followedArtists`, `currentIndex` 필드 제거됨. `HomeScreen(viewModel, onNavigateToSchedule)` — `themeManager` 파라미터 제거됨.

- [ ] **Step 1: HomeViewModel.kt를 아래 내용으로 교체**

```kotlin
package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.repository.ArtistRepository
import com.nemuria.miya.util.DDayCalculator
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

private const val MIYA_ARTIST_ID = "nemuria_miya"

data class HomeUiState(
    val vtuberName: String = "로드 중...",
    val artistImageUrl: String? = null,
    val daysSinceMeeting: Long = 0,
    val upcomingAnniversary: String = "",
    val daysToAnniversary: Long = 0,
    val isStreamOnline: Boolean = false,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val dateTimeProvider: DateTimeProvider,
        private val artistRepository: ArtistRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(HomeUiState())
        val uiState: StateFlow<HomeUiState> = _uiState

        init {
            observeMiyaArtist()
        }

        private fun observeMiyaArtist() {
            viewModelScope.launch {
                artistRepository.getAllArtists().collectLatest { artists ->
                    val miya = artists.find { it.id == MIYA_ARTIST_ID } ?: return@collectLatest

                    val today = dateTimeProvider.nowLocalDate()
                    val meetingDate = LocalDate.of(2024, 1, 1)
                    val daysSince = DDayCalculator.getDaysSince(meetingDate, today)

                    _uiState.update {
                        it.copy(
                            vtuberName = miya.name,
                            artistImageUrl = miya.imageUrl,
                            daysSinceMeeting = daysSince,
                            upcomingAnniversary = "생일",
                            daysToAnniversary = DDayCalculator.getDaysUntil(LocalDate.of(today.year, 10, 15), today),
                            isStreamOnline = true,
                        )
                    }
                }
            }
        }
    }
```

- [ ] **Step 2: HomeScreen.kt를 아래 내용으로 교체**

```kotlin
package com.nemuria.miya.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.ui.components.GothicCard
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNavigateToSchedule: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()

    HomeContent(
        uiState = uiState,
        onNavigateToSchedule = onNavigateToSchedule,
    )
}

@Composable
fun HomeContent(
    uiState: HomeUiState,
    onNavigateToSchedule: () -> Unit = {},
) {
    val colors = MiyaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // 1. 버튜버 비주얼 영역
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp),
        ) {
            if (uiState.artistImageUrl != null) {
                AsyncImage(
                    model = uiState.artistImageUrl,
                    contentDescription = "Streamer Main Image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceA),
                )
            }

            // 그라데이션 오버레이 (텍스트 가독성)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.background.copy(alpha = 0.3f),
                                colors.background,
                            ),
                            startY = 450f,
                        ),
                    ),
            )

            // 하단 텍스트 (스트리머 정보)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    text = uiState.vtuberName,
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.primary,
                )
                Text(
                    text = if (uiState.isStreamOnline) "● LIVE NOW" else "OFFLINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (uiState.isStreamOnline) Color.Red else colors.neutral,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GothicCard(
                modifier = Modifier
                    .weight(1f),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = "${uiState.daysSinceMeeting}",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                    Text(text = "우리가 만난 날짜", color = colors.primary)
                }
            }
            GothicCard(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = "${uiState.daysToAnniversary}",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                    Text(
                        text = "다음 ${uiState.upcomingAnniversary}까지",
                        color = colors.primary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 방송 스케줄 버튼
        GothicCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clickable { onNavigateToSchedule() },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(text = "이번 주 방송 스케줄", color = colors.primary.copy(alpha = 0.7f))
                    Text(text = "편성표 확인하기", color = colors.primary)
                }
                Text(text = "▶", color = colors.primary)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Spacer(modifier = Modifier.height(120.dp))
    }
}

@Preview(showBackground = true, name = "Light Mode")
@Composable
fun HomePreview() {
    MiyaTheme {
        HomeContent(
            uiState = HomeUiState(
                vtuberName = "미야",
                isStreamOnline = true,
                daysSinceMeeting = 100,
                upcomingAnniversary = "1주년",
                daysToAnniversary = 265,
            ),
        )
    }
}
```

- [ ] **Step 3: MainActivity.kt의 HomeScreen 호출부에서 themeManager 인자 제거**

`app/src/main/java/com/nemuria/miya/MainActivity.kt`에서 아래 블록을 찾는다:

```kotlin
                                "home" -> {
                                    HomeScreen(
                                        onNavigateToSchedule = { currentScreen = "schedule" },
                                        themeManager = themeManager,
                                    )
                                }
```

다음으로 교체:

```kotlin
                                "home" -> {
                                    HomeScreen(
                                        onNavigateToSchedule = { currentScreen = "schedule" },
                                    )
                                }
```

- [ ] **Step 4: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home/HomeViewModel.kt app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt app/src/main/java/com/nemuria/miya/MainActivity.kt
git commit -m "refactor: render Home as a single miya artist instead of a followed-artist pager"
```

---

### Task 3: Shop을 플레이스홀더로 정리 (스트리머 그리드/팔로우/보이스 구매 UI 제거)

**Files:**
- Delete: `app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `ShopScreen()` — 파라미터 없는 단순 Composable, `ArtistRepository`/`VoiceRepository`에 대한 의존성 없음. `MainActivity`의 `"shop" -> { ShopScreen() }` 호출부는 변경 없이 그대로 컴파일됨(이미 인자 없이 호출 중).

- [ ] **Step 1: ShopViewModel.kt 삭제**

`app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt`를 삭제한다.

- [ ] **Step 2: ShopScreen.kt를 아래 내용으로 교체**

```kotlin
package com.nemuria.miya.ui.shop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun ShopScreen() {
    val colors = MiyaTheme.colors

    Scaffold(
        containerColor = colors.background,
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "테마 상점 준비 중",
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
```

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt
git rm app/src/main/java/com/nemuria/miya/ui/shop/ShopViewModel.kt
git commit -m "refactor: gut Shop to a placeholder ahead of the future theme-shop rebuild"
```

---

### Task 4: ArtistRepository와 Artist 모델에서 팔로우 관련 코드 제거

Task 1~3을 마치면 `setFollowed`, `getAllArtistsWithFollowState`, `getFollowedArtists`, `Artist.isFollowed`를 호출/참조하는 곳이 코드베이스에 더 이상 없다 (Onboarding·Home·Shop 모두 정리됨). `AlarmViewModel`은 `getAllArtists()`만 사용하므로 영향 없음.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/repository/Repositories.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/ArtistRepositoryImpl.kt`
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `ArtistRepository { fun getAllArtists(): Flow<List<Artist>>; suspend fun upsertArtist(artist: Artist) }`. `Artist(id, name, imageUrl)` — `isFollowed` 필드 제거.

- [ ] **Step 1: Repositories.kt의 ArtistRepository 인터페이스 수정**

`app/src/main/java/com/nemuria/miya/domain/repository/Repositories.kt`에서 다음 블록을 찾는다:

```kotlin
interface ArtistRepository {
    fun getAllArtists(): Flow<List<Artist>>
    fun getAllArtistsWithFollowState(): Flow<List<Artist>>
    fun getFollowedArtists(): Flow<List<Artist>>
    suspend fun upsertArtist(artist: Artist)
    suspend fun setFollowed(artistId: String, isFollowed: Boolean)
}
```

다음으로 교체:

```kotlin
interface ArtistRepository {
    fun getAllArtists(): Flow<List<Artist>>
    suspend fun upsertArtist(artist: Artist)
}
```

주석에 있는 "아티스트 팔로우 상태 관리" 관련 문구도 아래처럼 다듬는다. 바로 위 KDoc 블록:

```kotlin
/**
 * 아티스트 팔로우 상태 관리.
 * 현재 구현: Room 로컬 DB (Mock)
 * 추후 교체: Firebase Auth + Firestore 기반 구현체
 */
```

을 아래로 교체:

```kotlin
/**
 * 아티스트(miya) 정보 조회.
 */
```

- [ ] **Step 2: ArtistRepositoryImpl.kt를 아래 내용으로 교체**

```kotlin
package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Artist
import com.nemuria.miya.domain.repository.ArtistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject

class ArtistRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    @ApplicationScope private val appScope: CoroutineScope,
) : ArtistRepository {

    /**
     * 앱 레벨에서 캐싱된 streamers 컬렉션 Flow.
     * 구독자가 없으면 5초 후 Firestore 연결 자동 해제, 구독 재개 시 재연결.
     */
    private val allArtistsShared = firestore.collection("streamers")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.map { doc ->
                Artist(
                    id = doc.id,
                    name = doc.getString("name") ?: "알 수 없는 아티스트",
                    imageUrl = doc.getString("mainImage"),
                )
            }
        }
        .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    override fun getAllArtists(): Flow<List<Artist>> = allArtistsShared

    override suspend fun upsertArtist(artist: Artist) {
        // Firestore에 직접 쓰는 로직 (어드민 또는 시스템 자동화 시 구현 가능)
    }
}
```

- [ ] **Step 3: Models.kt의 Artist 데이터 클래스 수정**

`app/src/main/java/com/nemuria/miya/domain/model/Models.kt`에서 다음 블록을 찾는다:

```kotlin
/**
 * 아티스트 정보.
 * [isFollowed] 는 로컬 Room DB에서 관리되며, 추후 서버 팔로우 데이터로 교체됩니다.
 */
data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val isFollowed: Boolean = false,
)
```

다음으로 교체:

```kotlin
/**
 * 아티스트(miya) 정보.
 */
data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
)
```

- [ ] **Step 4: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL (Task 1~3이 먼저 끝나 있어야 `isFollowed`/`setFollowed` 참조가 남아있지 않음)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/domain/repository/Repositories.kt app/src/main/java/com/nemuria/miya/data/repository/ArtistRepositoryImpl.kt app/src/main/java/com/nemuria/miya/domain/model/Models.kt
git commit -m "refactor: drop follow-state plumbing from ArtistRepository and Artist model"
```

---

### Task 5: Room의 죽은 ArtistDao/ArtistEntity 제거

`ArtistRepositoryImpl`은 Firestore만 사용하고 있고, Room의 `ArtistDao`/`ArtistEntity`는 어떤 Repository에서도 주입되어 쓰인 적이 없는 죽은 코드다 (`DatabaseModule.provideArtistDao()`가 제공은 하지만 아무도 `@Inject`하지 않음). `fallbackToDestructiveMigration()`을 쓰고 있으므로 별도 마이그레이션 스크립트 없이 버전만 올리면 된다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Database.kt`
- Modify: `app/src/main/java/com/nemuria/miya/data/local/Entities.kt`
- Modify: `app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `MiyaDatabase`에 `artistDao()`가 더 이상 존재하지 않음. DB 버전 6 → 7.

- [ ] **Step 1: Database.kt에서 ArtistDao 제거 및 버전업**

`app/src/main/java/com/nemuria/miya/data/local/Database.kt`에서 다음 블록을 찾는다:

```kotlin
// =================================================================
// 아티스트 & 보이스 DAO (임시 Mock — 추후 서버 연동으로 교체)
// =================================================================

@Dao
interface ArtistDao {
    @Query("SELECT * FROM artists")
    fun getAllArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE isFollowed = 1")
    fun getFollowedArtists(): Flow<List<ArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtist(artist: ArtistEntity)

    @Query("UPDATE artists SET isFollowed = :isFollowed WHERE id = :artistId")
    suspend fun setFollowed(artistId: String, isFollowed: Boolean)
}

@Dao
interface VoiceAssetDao {
```

다음으로 교체 (ArtistDao 블록만 삭제, VoiceAssetDao는 유지):

```kotlin
// =================================================================
// 보이스 DAO
// =================================================================

@Dao
interface VoiceAssetDao {
```

그리고 아래 `@Database` 선언 블록:

```kotlin
@Database(
    entities = [
        AlarmEntity::class,
        DDayEntity::class,
        StreamScheduleEntity::class,
        ArtistEntity::class,
        VoiceAssetEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
    abstract fun artistDao(): ArtistDao
    abstract fun voiceAssetDao(): VoiceAssetDao
}
```

다음으로 교체:

```kotlin
@Database(
    entities = [
        AlarmEntity::class,
        DDayEntity::class,
        StreamScheduleEntity::class,
        VoiceAssetEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
@TypeConverters(MiyaTypeConverters::class)
abstract class MiyaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun streamScheduleDao(): StreamScheduleDao
    abstract fun voiceAssetDao(): VoiceAssetDao
}
```

- [ ] **Step 2: Entities.kt에서 ArtistEntity 제거**

`app/src/main/java/com/nemuria/miya/data/local/Entities.kt`에서 다음 블록을 삭제한다:

```kotlin
/**
 * 아티스트 정보를 로컬에 저장.
 * [isFollowed] 는 사용자가 해당 아티스트를 팔로우했는지 여부.
 * 추후 로그인 구현 후 서버 팔로우 데이터로 교체됩니다.
 */
@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val imageUrl: String?,
    val isFollowed: Boolean = false,
)

```

그 바로 위 섹션 주석 `// 아티스트 & 보이스 엔티티 (임시 Mock — 추후 서버 연동으로 교체)`는 아래로 다듬는다:

```kotlin
// =================================================================
// 보이스 엔티티
// =================================================================
```

- [ ] **Step 3: DatabaseModule.kt에서 ArtistDao 프로바이더 제거**

`app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt`에서 다음 줄을 삭제한다:

```kotlin
import com.nemuria.miya.data.local.ArtistDao
```

그리고 다음 블록을 삭제한다:

```kotlin
    @Provides
    fun provideArtistDao(database: MiyaDatabase): ArtistDao = database.artistDao()

```

- [ ] **Step 4: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/data/local/Database.kt app/src/main/java/com/nemuria/miya/data/local/Entities.kt app/src/main/java/com/nemuria/miya/di/DatabaseModule.kt
git commit -m "chore: remove unused Room ArtistDao/ArtistEntity, bump db version to 7"
```

---

## 최종 검증 (전체 태스크 완료 후)

- [ ] `./gradlew :app:assembleDebug` 전체 빌드 성공 확인
- [ ] 에뮬레이터/기기에서 앱 실행 후 수동 확인:
  - 로그인 → 온보딩 화면 없이 바로 Home 진입
  - Home에 miya 이미지/이름/D-Day 카드/스케줄 버튼이 정상 표시
  - 바텀 네비게이션에서 Shop 진입 시 "테마 상점 준비 중" 플레이스홀더 표시
  - 알람 생성/편집이 기존과 동일하게 동작 (이번 변경의 영향을 받지 않아야 함)
