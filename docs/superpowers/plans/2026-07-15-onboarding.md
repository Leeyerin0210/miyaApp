# 온보딩(코치마크 가이드 투어) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 로그인 직후 최초 1회, 홈 화면과 알람 탭 위에 말풍선 코치마크 3개(미야 소개 → 방송알람 가치 → 목소리알람 가치)가 순서대로 나타나 실제 UI 요소를 가리키며 소개하고, 이어서 기존 권한 요청 다이얼로그와 새 "첫 알람 만들기" CTA 화면까지 마친 뒤 온보딩 완료 플래그를 저장한다.

**Architecture:** Kotlin + Jetpack Compose(MVVM) + Hilt DI. 온보딩 진행 상태는 `OnboardingStep`이라는 순수 enum으로 표현하고, `MainActivity`가 이 상태와 코치마크가 가리킬 타겟의 화면 좌표(`Rect`)를 들고 있는다. `HomeScreen`/`AlarmScreen`은 각자의 타겟 컴포저블에 `onGloballyPositioned`를 달아 좌표를 `MainActivity`로 올려보내고, `MainActivity`는 그 좌표로 `CoachMarkOverlay`를 최상단 레이어에 그린다. 기존 `AlarmPermissionDialog`/`AlarmEditPage`/`MiyaBottomNavigationBar` 등은 그대로 재사용한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, SharedPreferences, JUnit(순수 로직만)

## Global Constraints

- 이 저장소엔 Compose UI에 대한 실질 유닛/계측 테스트가 없다(`app/src/test`에는 순수 함수 테스트만 존재, `app/src/androidTest`는 보일러플레이트뿐). 순수 로직(`OnboardingStep`)은 JUnit으로 테스트하고, Compose 코드는 각 태스크 종료 시 `./gradlew :app:compileDebugKotlin` 컴파일 성공 + 수동 시나리오 확인으로 검증을 대체한다.
- 기존 파일별 코드 스타일(4-space indent, 한국어 주석은 "왜"만 짧게)을 각 파일 기존 스타일대로 유지한다.
- 좌표 계산은 `boundsInRoot()`를 쓴다(`boundsInWindow()` 아님) — 타겟 컴포저블과 `CoachMarkOverlay`가 `MainActivity`의 같은 Compose 루트 트리 안에 있으므로 루트 기준 좌표만 일치시키면 된다.
- 기존 `permission_dialog_shown` 플래그(SharedPreferences `miya_prefs`)를 쓰던 유저는 새 `onboarding_completed` 플래그가 없어도 온보딩을 다시 보지 않는다(두 플래그 중 하나라도 true면 이미 완료로 간주) — 앱을 이미 써본 유저에게 전체 온보딩이 갑자기 다시 뜨는 회귀를 막기 위함.
- 온보딩 완료 플래그는 5단계(첫 알람 CTA)에서 "첫 알람 만들기" 또는 "나중에 할게" 중 하나를 탭하는 시점에 저장한다. 1~4단계 도중 앱을 종료하면 다음 실행 시 처음(1단계)부터 다시 보여준다 — 별도의 중간 재개 로직은 만들지 않는다(YAGNI, 스펙의 "남은 논의 거리"에서 이 방식으로 확정).
- 각 태스크 경계에서 프로젝트가 컴파일되어야 한다(빌드가 깨진 채 커밋 금지).

---

### Task 1: `OnboardingStep` 순수 모델

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingStep.kt`
- Test: `app/src/test/java/com/nemuria/miya/OnboardingStepTest.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `enum class OnboardingStep(val headline: String, val subcopy: String, val primaryButtonText: String) { HomeIntro, HomeBroadcast, AlarmVoice }`, 최상위 확장 함수 `fun OnboardingStep.next(): OnboardingStep?`. 이후 태스크들이 이 세 값과 `.next()`를 그대로 소비한다(호출부에서 `import com.nemuria.miya.ui.onboarding.next` 필요).

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/nemuria/miya/OnboardingStepTest.kt`:

```kotlin
package com.nemuria.miya

import com.nemuria.miya.ui.onboarding.OnboardingStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {

    @Test
    fun `HomeIntro 다음 단계는 HomeBroadcast`() {
        assertEquals(OnboardingStep.HomeBroadcast, OnboardingStep.HomeIntro.next())
    }

    @Test
    fun `HomeBroadcast 다음 단계는 AlarmVoice`() {
        assertEquals(OnboardingStep.AlarmVoice, OnboardingStep.HomeBroadcast.next())
    }

    @Test
    fun `AlarmVoice가 마지막 단계라 다음이 없다`() {
        assertNull(OnboardingStep.AlarmVoice.next())
    }
}
```

- [ ] **Step 2: 테스트 실패 확인**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.OnboardingStepTest"`
Expected: FAIL (컴파일 에러 — `com.nemuria.miya.ui.onboarding.OnboardingStep`가 아직 없음)

- [ ] **Step 3: 최소 구현 작성**

`app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingStep.kt` (신규 파일):

```kotlin
package com.nemuria.miya.ui.onboarding

/**
 * 로그인 직후 홈→알람 탭에 순서대로 붙는 코치마크 가이드 투어의 3단계.
 * headline/subcopy/primaryButtonText는 CoachMarkOverlay 말풍선에 그대로 표시된다.
 */
enum class OnboardingStep(
    val headline: String,
    val subcopy: String,
    val primaryButtonText: String,
) {
    HomeIntro(
        headline = "안녕, 나는 미야야",
        subcopy = "방송 알람이랑 목소리 알람으로 매일 함께할게",
        primaryButtonText = "다음",
    ),
    HomeBroadcast(
        headline = "방송 시작을 놓치지 마",
        subcopy = "방송이 시작하면 바로 알려줄게. 방해 금지 시간대도 설정할 수 있어",
        primaryButtonText = "다음",
    ),
    AlarmVoice(
        headline = "목소리로 깨는 아침",
        subcopy = "내가 직접 녹음한 목소리로 알람을 맞춰봐. 테마별로 새로운 목소리도 열려",
        primaryButtonText = "확인",
    ),
}

fun OnboardingStep.next(): OnboardingStep? = when (this) {
    OnboardingStep.HomeIntro -> OnboardingStep.HomeBroadcast
    OnboardingStep.HomeBroadcast -> OnboardingStep.AlarmVoice
    OnboardingStep.AlarmVoice -> null
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.OnboardingStepTest"`
Expected: BUILD SUCCESSFUL, 3 tests passed

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/onboarding/OnboardingStep.kt app/src/test/java/com/nemuria/miya/OnboardingStepTest.kt
git commit -m "feat: 온보딩 코치마크 단계(OnboardingStep) 순수 모델 추가"
```

---

### Task 2: `CoachMarkOverlay` 컴포저블

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/onboarding/CoachMarkOverlay.kt`

**Interfaces:**
- Consumes: 없음 (호출부가 `targetBounds: Rect?`를 넘겨줌 — Task 6에서 `MainActivity`가 제공)
- Produces: `@Composable fun CoachMarkOverlay(targetBounds: Rect?, headline: String, subcopy: String, primaryButtonText: String, onPrimaryClick: () -> Unit, onSkip: () -> Unit)` — Task 6이 그대로 호출한다.

- [ ] **Step 1: 컴포저블 작성**

`app/src/main/java/com/nemuria/miya/ui/onboarding/CoachMarkOverlay.kt` (신규 파일):

```kotlin
package com.nemuria.miya.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 실제 화면 위 타겟 요소를 하이라이트 테두리로 가리키고, 그 위/아래에 말풍선을 띄우는 코치마크.
 * targetBounds가 null이면(타겟이 아직 레이아웃되지 않은 첫 프레임) 아무것도 그리지 않는다 —
 * 잘못된 위치에 말풍선이 잠깐 깜빡이는 것을 막기 위함.
 */
@Composable
fun CoachMarkOverlay(
    targetBounds: Rect?,
    headline: String,
    subcopy: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    onSkip: () -> Unit,
) {
    if (targetBounds == null) return
    val colors = MiyaTheme.colors
    val density = LocalDensity.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val bubbleBelowTarget = targetBounds.center.y < screenHeightPx / 2f

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = Color.Black.copy(alpha = 0.45f))
            drawRoundRect(
                color = colors.primary,
                topLeft = targetBounds.topLeft,
                size = targetBounds.size,
                cornerRadius = CornerRadius(20f, 20f),
                style = Stroke(width = 4f),
            )
        }

        val bubbleAlignment = if (bubbleBelowTarget) Alignment.TopStart else Alignment.BottomStart
        val bubblePadding = with(density) {
            if (bubbleBelowTarget) {
                PaddingValues(top = (targetBounds.bottom + 16f).toDp())
            } else {
                PaddingValues(bottom = (screenHeightPx - targetBounds.top + 16f).toDp())
            }
        }

        Column(
            modifier = Modifier
                .align(bubbleAlignment)
                .padding(bubblePadding)
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceA)
                .padding(20.dp),
        ) {
            Text(text = headline, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceA)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = subcopy, fontSize = 13.sp, color = colors.onSurfaceB, lineHeight = 18.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "건너뛰기",
                    fontSize = 13.sp,
                    color = colors.neutral,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSkip,
                    ),
                )
                Button(
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.background,
                    ),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(primaryButtonText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}
```

- [ ] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/onboarding/CoachMarkOverlay.kt
git commit -m "feat: 코치마크 말풍선 오버레이(CoachMarkOverlay) 추가"
```

---

### Task 3: `FirstAlarmCtaScreen` 컴포저블 (5단계)

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/onboarding/FirstAlarmCtaScreen.kt`

**Interfaces:**
- Consumes: 없음
- Produces: `@Composable fun FirstAlarmCtaScreen(onCreateFirstAlarm: () -> Unit, onSkip: () -> Unit)` — Task 6이 그대로 호출한다.

- [ ] **Step 1: 컴포저블 작성**

`app/src/main/java/com/nemuria/miya/ui/onboarding/FirstAlarmCtaScreen.kt` (신규 파일):

```kotlin
package com.nemuria.miya.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/** 온보딩 5단계: 권한 요청 다음, 첫 알람 생성을 유도하는 전체화면 CTA. */
@Composable
fun FirstAlarmCtaScreen(
    onCreateFirstAlarm: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "이제 첫 알람을 만들어볼까?",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceA,
                textAlign = TextAlign.Center,
            )
            Text(
                modifier = Modifier.padding(top = 8.dp),
                text = "미야 목소리로 매일 아침을 깨워줄게",
                fontSize = 14.sp,
                color = colors.neutral,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onCreateFirstAlarm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.background,
                ),
                shape = RoundedCornerShape(50),
            ) {
                Text("첫 알람 만들기", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text(
                text = "나중에 할게",
                modifier = Modifier
                    .padding(top = 16.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSkip,
                    ),
                fontSize = 14.sp,
                color = colors.neutral.copy(alpha = 0.7f),
            )
        }
    }
}
```

- [ ] **Step 2: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/onboarding/FirstAlarmCtaScreen.kt
git commit -m "feat: 온보딩 5단계 첫 알람 만들기 CTA 화면 추가"
```

---

### Task 4: `HomeScreen`에 코치마크 타겟 연결 (1~2단계)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `com.nemuria.miya.ui.onboarding.OnboardingStep` (Task 1)
- Produces: `HomeScreen(..., onboardingStep: OnboardingStep? = null, onOnboardingTargetPositioned: (Rect) -> Unit = {})` — Task 6이 `MainActivity`의 `"home"` 분기에서 이 두 파라미터를 넘긴다.

- [ ] **Step 1: import 추가**

`app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt` 상단 import 블록에 추가:

```kotlin
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nemuria.miya.ui.onboarding.OnboardingStep
```

- [ ] **Step 2: `HomeScreen`/`HomeContent` 시그니처에 파라미터 추가**

`HomeScreen` 함수를 아래로 교체:

```kotlin
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()

    HomeContent(
        uiState = uiState,
        onToggleBroadcastAlarm = viewModel::toggleBroadcastAlarm,
        onNavigate = onNavigate,
        onboardingStep = onboardingStep,
        onOnboardingTargetPositioned = onOnboardingTargetPositioned,
    )
}
```

`HomeContent` 함수 시그니처 줄을 아래로 교체:

```kotlin
@Composable
fun HomeContent(
    uiState: HomeUiState,
    onToggleBroadcastAlarm: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val colors = MiyaTheme.colors
```

- [ ] **Step 3: 히어로 영역(1단계 타겟)에 좌표 캡처 추가**

히어로 `Box`의 `modifier`를 아래로 교체:

```kotlin
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coordinates ->
                    if (onboardingStep == OnboardingStep.HomeIntro) {
                        onOnboardingTargetPositioned(coordinates.boundsInRoot())
                    }
                },
        ) {
```

- [ ] **Step 4: 다음 방송 카드(2단계 타겟)에 좌표 캡처 추가**

`NextBroadcastCard(...)` 호출을 아래로 교체:

```kotlin
        NextBroadcastCard(
            nextBroadcast = uiState.nextBroadcast,
            alarmEnabled = uiState.broadcastAlarmEnabled,
            onToggleAlarm = onToggleBroadcastAlarm,
            onClick = { onNavigate("schedule") },
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    if (onboardingStep == OnboardingStep.HomeBroadcast) {
                        onOnboardingTargetPositioned(coordinates.boundsInRoot())
                    }
                },
        )
```

- [ ] **Step 5: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt
git commit -m "feat: HomeScreen에 코치마크 1~2단계 타겟 좌표 캡처 연결"
```

---

### Task 5: `AlarmScreen`에 코치마크 타겟 연결 + 첫 알람 자동 편집 트리거 (3단계, 5단계 보조)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt`

**Interfaces:**
- Consumes: `com.nemuria.miya.ui.onboarding.OnboardingStep` (Task 1)
- Produces: `AlarmScreen(..., startEditingTrigger: Int = 0, onboardingStep: OnboardingStep? = null, onOnboardingTargetPositioned: (Rect) -> Unit = {})` — Task 6이 `MainActivity`의 `"alarm"` 분기에서 이 세 파라미터를 넘긴다. `startEditingTrigger`는 기존 `backTrigger` 패턴과 동일하게, 값이 증가할 때마다 `viewModel.startEditing(null)`을 호출한다.

- [ ] **Step 1: import 추가**

`app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt` 상단 import 블록에 추가:

```kotlin
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nemuria.miya.ui.onboarding.OnboardingStep
```

- [ ] **Step 2: `AlarmScreen` 시그니처에 파라미터 추가 + 자동 편집 트리거**

`AlarmScreen` 함수를 아래로 교체:

```kotlin
@Composable
fun AlarmScreen(
    viewModel: AlarmViewModel = hiltViewModel(),
    onEditingStateChange: (Boolean) -> Unit = {},
    onNavigate: (String) -> Unit = {},
    backTrigger: Int = 0,
    startEditingTrigger: Int = 0,
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
```

기존 `LaunchedEffect(backTrigger) { ... }` 블록 바로 다음에 추가:

```kotlin
    LaunchedEffect(startEditingTrigger) {
        if (startEditingTrigger > 0) {
            viewModel.startEditing(null)
        }
    }
```

`AlarmContent(...)` 호출 마지막에 파라미터 두 개 추가 (기존 `onCancelEditing = { viewModel.stopEditing() },` 다음 줄):

```kotlin
        onboardingStep = onboardingStep,
        onOnboardingTargetPositioned = onOnboardingTargetPositioned,
    )
}
```

- [ ] **Step 3: `AlarmContent` 시그니처에 파라미터 추가**

`AlarmContent` 함수 시그니처의 마지막 파라미터(`onCancelEditing: () -> Unit = {},`) 다음 줄에 추가:

```kotlin
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
```

- [ ] **Step 4: `AlarmListHeader`에 좌표 캡처용 `modifier` 파라미터 추가**

`AlarmListHeader` 함수를 아래로 교체:

```kotlin
@Composable
private fun AlarmListHeader(
    count: Int,
    isSearching: Boolean,
    onSearchClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
```

- [ ] **Step 5: `AlarmListHeader` 호출부(3단계 타겟)에 좌표 캡처 연결**

`AlarmContent` 안의 `AlarmListHeader(...)` 호출을 아래로 교체:

```kotlin
                    AlarmListHeader(
                        count = alarms.size,
                        isSearching = isSearching,
                        onSearchClick = { isSearching = !isSearching },
                        onAddClick = onAddAlarmClick,
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            if (onboardingStep == OnboardingStep.AlarmVoice) {
                                onOnboardingTargetPositioned(coordinates.boundsInRoot())
                            }
                        },
                    )
```

- [ ] **Step 6: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt
git commit -m "feat: AlarmScreen에 코치마크 3단계 타겟 좌표 + 첫 알람 자동 편집 트리거 연결"
```

---

### Task 6: `MainActivity` 통합 — 온보딩 상태·플래그·네비게이션 배선

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt`

**Interfaces:**
- Consumes: `OnboardingStep`/`OnboardingStep.next()` (Task 1), `CoachMarkOverlay` (Task 2), `FirstAlarmCtaScreen` (Task 3), `HomeScreen(onboardingStep, onOnboardingTargetPositioned)` (Task 4), `AlarmScreen(startEditingTrigger, onboardingStep, onOnboardingTargetPositioned)` (Task 5)
- Produces: 없음 (최상위 조립 지점)

- [ ] **Step 1: import 추가**

`app/src/main/java/com/nemuria/miya/MainActivity.kt` 상단 import 블록에 추가:

```kotlin
import androidx.compose.ui.geometry.Rect
import com.nemuria.miya.ui.onboarding.CoachMarkOverlay
import com.nemuria.miya.ui.onboarding.FirstAlarmCtaScreen
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.onboarding.next
```

- [ ] **Step 2: 상태 선언 블록 교체**

아래 기존 블록을:

```kotlin
                var currentScreen by remember { mutableStateOf(startDestination) }
                var isEditingAlarm by remember { mutableStateOf(false) }
                var alarmBackTrigger by remember { mutableIntStateOf(0) }

                // 홈 화면 진입(최초 로그인 상태 또는 로그인 성공 직후) 시 원격 적용 테마 동기화
                LaunchedEffect(currentScreen) {
                    if (currentScreen == "home") themeManager.syncAppliedThemeFromRemote()
                }

                // 최초 설치 시 권한 안내 다이얼로그 표시 여부
                val prefs = remember { getSharedPreferences("miya_prefs", Context.MODE_PRIVATE) }
                var showPermissionDialog by remember {
                    mutableStateOf(!prefs.getBoolean("permission_dialog_shown", false))
                }
```

아래로 교체:

```kotlin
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

                // 4단계: 권한 안내 (기존 AlarmPermissionDialog 재사용)
                var showPermissionDialog by remember { mutableStateOf(false) }

                // 5단계: 첫 알람 만들기 CTA
                var showFirstAlarmCta by remember { mutableStateOf(false) }
```

- [ ] **Step 3: 로그인 성공 콜백에서 온보딩 시작**

아래 블록을:

```kotlin
                                "login" -> {
                                    com.nemuria.miya.ui.login.LoginScreen(
                                        onLoginSuccess = { currentScreen = "home" },
                                    )
                                }
```

아래로 교체:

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

- [ ] **Step 4: `"home"` 분기에 온보딩 파라미터 전달**

아래 블록을:

```kotlin
                                "home" -> {
                                    HomeScreen(
                                        onNavigate = { currentScreen = it },
                                        themeManager = themeManager,
                                    )
                                }
```

아래로 교체:

```kotlin
                                "home" -> {
                                    HomeScreen(
                                        onNavigate = { currentScreen = it },
                                        themeManager = themeManager,
                                        onboardingStep = onboardingStep,
                                        onOnboardingTargetPositioned = { coachMarkTargetBounds = it },
                                    )
                                }
```

- [ ] **Step 5: `"alarm"` 분기에 온보딩 파라미터 전달**

아래 블록을:

```kotlin
                                "alarm" -> {
                                    AlarmScreen(
                                        onEditingStateChange = { isEditingAlarm = it },
                                        onNavigate = { currentScreen = it },
                                        backTrigger = alarmBackTrigger,
                                    )
                                }
```

아래로 교체:

```kotlin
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
```

- [ ] **Step 6: 코치마크 오버레이 레이어 + 권한/첫 알람 CTA 레이어 교체**

하단 내비게이션 바 블록(`// 2. 하단 고정 내비게이션 바 ... }`) 바로 다음, 기존 권한 다이얼로그 블록 전체를 아래로 교체:

기존 (교체 대상):

```kotlin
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
```

새 내용:

```kotlin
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
```

- [ ] **Step 7: 컴파일 검증**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 8: 수동 시나리오 검증**

에뮬레이터/기기에 설치 후 아래 표대로 확인 (`adb shell pm clear com.nemuria.miya`로 `miya_prefs` 초기화 후 시작):

| 단계 | 조작 | 기대 결과 |
|---|---|---|
| 1 | 구글 로그인 완료 | 홈 화면 캐릭터 이미지에 "안녕, 나는 미야야" 말풍선이 붙어서 뜬다 |
| 2 | 말풍선 "다음" 탭 | 같은 홈 화면에서 다음 방송 카드에 "방송 시작을 놓치지 마" 말풍선이 붙는다 |
| 3 | 말풍선 "다음" 탭 | 자동으로 알람 탭으로 전환되고, "알람 추가" 버튼에 "목소리로 깨는 아침" 말풍선이 붙는다(버튼 텍스트는 "확인") |
| 4 | 말풍선 "확인" 탭 | 권한 안내 다이얼로그(`AlarmPermissionDialog`)가 뜬다 |
| 5 | 권한 다이얼로그 "나중에" 탭 | "첫 알람을 만들어볼까?" 전체화면 CTA가 뜬다 |
| 6 | CTA "첫 알람 만들기" 탭 | 알람 탭의 알람 편집 화면(`AlarmEditPage`)이 바로 열린다 |
| 7 | 앱을 완전히 종료 후 재실행 | 온보딩이 다시 뜨지 않고 바로 홈 화면이 보인다 |
| 8 | (별도 설치) 2단계 말풍선에서 "건너뛰기" 탭 | 투어가 즉시 종료되고 권한 안내 다이얼로그로 바로 이동한다 |

Expected: 표의 모든 행이 설명대로 동작

- [ ] **Step 9: Commit**

```bash
git add app/src/main/java/com/nemuria/miya/MainActivity.kt
git commit -m "feat: MainActivity에 온보딩 코치마크 투어·권한·첫 알람 CTA 플로우 배선"
```

---

## Self-Review 메모

- **스펙 커버리지**: `2026-07-15-onboarding-design.md`의 1~3단계(코치마크 투어) → Task 1,2,4,5,6. 4단계(권한 요청) → Task 6에서 기존 `AlarmPermissionDialog` 재사용 + 트리거 방식만 변경. 5단계(첫 알람 CTA) → Task 3,5,6. 완료 플래그/구 플래그 흡수 → Task 6 Global Constraints + Step 2. 건너뛰기/뒤로가기 공통 요소 → 건너뛰기는 Task 6 Step 6에 반영. 뒤로가기 정책은 스펙에서도 "구현 계획 단계에서 확정"으로 남겨뒀던 항목이라, 이 플랜에서는 기본 Android 뒤로가기 동작(코치마크 오버레이가 떠 있어도 시스템 뒤로가기를 별도로 가로채지 않음 — 즉 뒤로가기 시 현재 탭에서 벗어나거나 앱이 백그라운드로 감)을 그대로 채택했다. 더 정교한 처리가 필요하면 별도 후속 작업으로 뺀다.
- **타입 일관성**: `OnboardingStep`/`next()`(Task 1) → `CoachMarkOverlay`(Task 2, 직접 값만 받음, 타입 의존 없음) → `HomeScreen`/`AlarmScreen`(Task 4,5, `OnboardingStep?` 그대로 사용) → `MainActivity`(Task 6, `OnboardingStep.next()` 확장 함수 그대로 사용) 전부 동일한 시그니처로 맞춰져 있다.
- **플레이스홀더 스캔**: 없음 — 모든 스텝에 실제 코드/명령어가 포함되어 있다.
