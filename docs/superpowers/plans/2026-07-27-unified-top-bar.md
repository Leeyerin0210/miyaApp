# 상단바 통일 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 바텀 탭 네 화면의 상단바를 공용 컴포넌트 하나로 모아 제목·규격·동작을 통일한다.

**Architecture:** `MiyaTopBar` 컴포저블 하나를 만들고 각 화면의 자체 헤더를 걷어낸다. 홈은 히어로 이미지가 제목 역할을 하므로 손대지 않는다.

**Tech Stack:** Kotlin, Jetpack Compose

## Global Constraints

- 제목은 **한글**, 바텀 탭 라벨과 같은 낱말: `알람`·`테마`·`스케줄`·`마이`.
- 규격: **24sp Bold**, 색 `MiyaTheme.colors.primary`, 패딩 **가로 20dp / 세로 12dp**.
- 최상위 탭에는 **뒤로가기를 그리지 않는다**.
- **부제를 쓰지 않는다.**
- 홈(`HomeScreen`)은 건드리지 않는다.
- 주석은 한국어로, 왜 그렇게 했는지를 적는다.

---

### Task 1: MiyaTopBar 컴포넌트

**Files:**
- Create: `app/src/main/java/com/nemuria/miya/ui/components/MiyaTopBar.kt`

**Interfaces:**
- Consumes: `MiyaTheme.colors`
- Produces: `MiyaTopBar(title: String, modifier: Modifier, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit)`

- [ ] **Step 1: 컴포넌트 작성**

```kotlin
package com.nemuria.miya.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 화면 상단 제목줄.
 *
 * 예전에는 다섯 화면이 각자 상단바를 만들어서 제목 크기가 20/24/36sp 세 종류,
 * 색이 두 종류, 언어도 한글과 영어가 섞여 있었다. 한 곳에 모아 둔다.
 *
 * [onBack]이 null이면 화살표를 그리지 않는다. 바텀 탭 최상위 화면에는 돌아갈
 * 곳이 없으므로 전부 null이다. 하위 화면이 생기면 그때 넘긴다.
 */
@Composable
fun MiyaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "뒤로가기",
                tint = colors.primary,
                modifier = Modifier
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBack,
                    ),
            )
            Spacer(modifier = Modifier.size(12.dp))
        }
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
        )
        // 제목과 액션 사이를 밀어내 액션이 항상 오른쪽 끝에 붙게 한다.
        Spacer(modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            content = actions,
        )
    }
}
```

- [ ] **Step 2: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/components/MiyaTopBar.kt
git commit -m "feat: 화면 상단 제목줄을 공용 컴포넌트로 만든다"
```

---

### Task 2: 알람 화면 적용

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt`

**Interfaces:**
- Consumes: Task 1의 `MiyaTopBar`
- Produces: 없음

- [ ] **Step 1: 호출부 교체**

`AlarmTopBar(onSettingsClick = { onNavigate("profile") })` 를 아래로 바꾼다.

```kotlin
                    MiyaTopBar(title = "알람") {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "설정",
                            tint = MiyaTheme.colors.primary,
                            modifier = Modifier
                                .size(26.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onNavigate("profile") },
                                ),
                        )
                    }
```

- [ ] **Step 2: 옛 AlarmTopBar 삭제**

`private fun AlarmTopBar(...)` 전체와 그 위 주석(`/** 홈 상단바...와 동일한 스타일 ... */`)을 지운다. 다른 곳에서 쓰지 않는다.

- [ ] **Step 3: 안 쓰게 된 import 정리**

`AlarmTopBar`만 쓰던 import가 남으면 컴파일 경고가 난다. 컴파일 결과를 보고 정리한다.

- [ ] **Step 4: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/alarm/AlarmScreen.kt
git commit -m "refactor: 알람 화면이 공용 상단바를 쓴다"
```

---

### Task 3: 테마 화면 적용 (부제 제거)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt:60-85`

**Interfaces:**
- Consumes: Task 1의 `MiyaTopBar`
- Produces: 없음

- [ ] **Step 1: 헤더 블록 교체**

`Spacer(height = 24.dp)` 부터 부제 `Text` 까지를 아래로 바꾼다.

```kotlin
            MiyaTopBar(title = "테마") {
                IconButton(onClick = { viewModel.openCodeDialog() }) {
                    Icon(Icons.Default.Add, contentDescription = "코드 입력", tint = colors.primary)
                }
            }
```

`Voice Shop` 제목, `새로운 테마와 목소리를 찾아보세요.` 부제, 그 사이 `Spacer` 를 모두 지운다. 부제 다음의 `Spacer(height = 16.dp)` 는 필터 칩과의 간격이므로 남긴다.

주의: `MiyaTopBar`가 좌우 20dp 패딩을 스스로 갖는다. 이 화면의 부모 `Column`에 이미 가로 패딩이 있으면 이중으로 들어가므로, 부모 패딩을 확인해 겹치면 `MiyaTopBar` 를 부모 패딩 바깥으로 빼거나 부모 패딩을 조정한다.

- [ ] **Step 2: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/shop/ShopScreen.kt
git commit -m "refactor: 테마 화면이 공용 상단바를 쓰고 부제를 뺀다"
```

---

### Task 4: 스케줄·마이 화면 적용 (뒤로가기 제거)

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt:334-358`
- Modify: `app/src/main/java/com/nemuria/miya/ui/profile/ProfileScreen.kt:63-83`

**Interfaces:**
- Consumes: Task 1의 `MiyaTopBar`
- Produces: 없음

- [ ] **Step 1: ScheduleHeader 교체**

`ScheduleHeader(onBack = ...)` 호출을 `MiyaTopBar(title = "스케줄")` 로 바꾸고, `private fun ScheduleHeader(...)` 를 지운다.

`ScheduleScreen`의 `onBack` 파라미터는 `MainActivity`가 넘기고 있으므로 시그니처는 그대로 둔다. 나중에 개편할 때 되살릴 자리다. 안 쓰는 파라미터 경고가 나면 `@Suppress("UNUSED_PARAMETER")` 대신 주석으로 이유를 남긴다.

- [ ] **Step 2: ProfileScreen 헤더 교체**

`LazyColumn` 첫 `item` 안의 `Row(...) { Icon(ArrowBack); Text("설정") }` 을 아래로 바꾼다.

```kotlin
        item {
            MiyaTopBar(title = "마이")
            Spacer(Modifier.height(24.dp))
        }
```

`ProfileScreen`의 `onBack` 파라미터도 같은 이유로 시그니처만 남긴다.

주의: `ProfileScreen`의 `LazyColumn`에 `.padding(16.dp)` 가 걸려 있다. `MiyaTopBar`가 가로 20dp를 더 넣으므로 제목이 36dp 안쪽에서 시작해 다른 화면과 어긋난다. `LazyColumn`의 가로 패딩을 0으로 두고 아래 항목들에만 패딩을 주거나, `MiyaTopBar`에 `Modifier.padding(horizontal = (-16).dp)` 대신 구조를 고쳐서 맞춘다.

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt app/src/main/java/com/nemuria/miya/ui/profile/ProfileScreen.kt
git commit -m "refactor: 스케줄·마이 화면이 공용 상단바를 쓰고 뒤로가기를 뺀다"
```

---

### Task 5: 눈으로 확인

**Files:** 없음

**Interfaces:**
- Consumes: Task 1~4
- Produces: 없음

- [ ] **Step 1: 설치**

Run: `./gradlew :app:installDebug`

- [ ] **Step 2: 다섯 탭을 순서대로 캡처**

바텀 탭 좌표(화면 1080×2424 기준): 홈 `124,2278` / 알람 `332,2278` / 테마 `539,2278` / 스케줄 `747,2278` / 마이 `955,2278`

```bash
ADB="/c/Users/user/AppData/Local/Android/Sdk/platform-tools/adb.exe"
i=0
for X in 124 332 539 747 955; do
  i=$((i+1))
  "$ADB" -s emulator-5554 shell input tap $X 2278
  sleep 2
  "$ADB" -s emulator-5554 exec-out screencap -p > tab_$i.png
done
```

- [ ] **Step 3: 확인 항목**

- 알람·테마·스케줄·마이의 제목이 각각 `알람`·`테마`·`스케줄`·`마이`이고 탭 라벨과 같다
- 네 화면의 제목 크기·색·좌측 시작 위치가 같다
- 스케줄과 마이에 뒤로가기 화살표가 없다
- 테마 화면에 부제가 없고 필터 칩이 위로 올라왔다
- 홈은 예전과 같다 (히어로 이미지 + 종·설정 아이콘)

`describe` 로 제목들의 `frame.x` 가 같은지 숫자로 확인하면 좌측 정렬을 눈대중하지 않아도 된다.
