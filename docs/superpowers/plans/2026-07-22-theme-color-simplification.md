# 테마 색상 시스템 단순화 구현 플랜

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 테마가 정하는 색을 강조색(primary) 하나로 줄이고, 바탕·글자색은 앱 고정 상수로, secondary·onPrimary는 primary에서 파생시킨다.

**Architecture:** 색 조립 로직을 `buildMiyaColors(primary, isDark)`라는 순수 함수로 분리해 JVM 단위 테스트로 검증한다. `ThemeManager`는 `MiyaColors`를 모르게 되고 hex 문자열 2개(primaryLight/primaryDark)와 폰트·이미지만 보유한다. Firestore 스키마는 `primaryLight`/`primaryDark`로 바뀌지만 읽기 폴백 체인을 두어 기존 문서를 그대로 지원한다.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Firebase Firestore, JUnit4 (JVM 단위 테스트), React + TypeScript (관리자 웹)

설계 문서: `docs/superpowers/specs/2026-07-22-theme-color-simplification-design.md`

## Global Constraints

- 고정 중성 상수는 현재 기본 팔레트 값을 **그대로** 승계한다. 라이트 `background #F5F5F5`, `surface #FFFFFF`, `surfaceMuted #EDEBE8`, `ink #3A3632`, `inkMuted #9C9892`. 다크 `background #1A1A1A`, `surface #242424`, `surfaceMuted #2E2C29`, `ink #EDEBE8`, `inkMuted #8A8680`.
- 기본 테마 primary는 라이트 `#C5A059`, 다크 `#D9B978`.
- secondary 파생 비율은 `0.22`.
- onPrimary 휘도 임계값은 `0.5`.
- 색 계산은 sRGB 공간에서 채널별 선형 보간으로 한다. `androidx.compose.ui.graphics.lerp`는 Oklab 공간에서 보간하므로 **쓰지 않는다**.
- 단위 테스트는 Android 프레임워크 API를 호출하면 안 된다(`app/build.gradle.kts`에 `testOptions.unitTests.isReturnDefaultValues` 설정이 없어 `android.graphics.*` 호출은 예외를 던진다).
- 커밋 메시지는 한국어, `feat:`/`refactor:`/`test:` 접두사를 쓴다.
- `ThemeRepositoryImpl`의 `MiyaThemeDebug` 언락 관련 로그(`unlockTheme`, `unlockedIdsShared`, 갤러리 재계산)는 **건드리지 않는다**. 별도의 언락 uid 버그 수정에 딸린 것이다. `ThemeManager`의 동일 태그 로그는 Task 6에서 해당 코드와 함께 사라진다.

---

### Task 1: 순수 Kotlin hex 파서

`String.toColor()`가 `android.graphics.Color.parseColor`를 쓰고 있어 JVM 단위 테스트에서 호출할 수 없다. 이후 모든 색 테스트의 전제이므로 먼저 걷어낸다.

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/theme/Color.kt:24-34`
- Test: `app/src/test/java/com/nemuria/miya/ui/theme/ColorParsingTest.kt` (신규)

**Interfaces:**
- Consumes: 없음
- Produces: `fun String.toColor(): Color` — 패키지 `com.nemuria.miya.ui.theme`. `#RRGGBB`와 `#AARRGGBB`를 받고, 파싱 실패 시 `Color.Gray`를 반환한다. 동작 계약은 기존과 동일하다.

- [ ] **Step 1: 실패하는 테스트를 쓴다**

`app/src/test/java/com/nemuria/miya/ui/theme/ColorParsingTest.kt`:

```kotlin
package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorParsingTest {

    @Test
    fun `6자리 hex를 불투명 색으로 파싱한다`() {
        assertEquals(0xFFC5A059.toInt(), "#C5A059".toColor().toArgb())
    }

    @Test
    fun `앞의 샵 없이도 파싱한다`() {
        assertEquals(0xFFC5A059.toInt(), "C5A059".toColor().toArgb())
    }

    @Test
    fun `8자리 hex는 알파를 포함해 파싱한다`() {
        assertEquals(0xAAFFD700.toInt(), "#AAFFD700".toColor().toArgb())
    }

    @Test
    fun `잘못된 문자열은 회색으로 폴백한다`() {
        assertEquals(Color.Gray.toArgb(), "#GGGGGG".toColor().toArgb())
        assertEquals(Color.Gray.toArgb(), "허접".toColor().toArgb())
        assertEquals(Color.Gray.toArgb(), "".toColor().toArgb())
    }

    @Test
    fun `앞뒤 공백을 무시한다`() {
        assertEquals(0xFFC5A059.toInt(), "  #C5A059  ".toColor().toArgb())
    }
}
```

- [ ] **Step 2: 실패를 확인한다**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.ui.theme.ColorParsingTest"`

Expected: FAIL. `android.graphics.Color.parseColor`가 `RuntimeException: Method parseColor in android.graphics.Color not mocked`를 던진다.

- [ ] **Step 3: 순수 Kotlin 구현으로 교체한다**

`Color.kt`의 24-34행을 통째로 대체:

```kotlin
/**
 * hex 문자열("#FFD700" 또는 "#AAFFD700")을 Compose [Color]로 변환한다.
 * 파싱에 실패하면 [Color.Gray]를 돌려준다.
 *
 * android.graphics.Color.parseColor를 쓰지 않는다 — 순수 Kotlin이라야
 * JVM 단위 테스트에서 색 파생 규칙을 검증할 수 있다.
 */
fun String.toColor(): Color {
    val hex = trim().removePrefix("#")
    val argb = when (hex.length) {
        6 -> hex.toLongOrNull(16)?.or(0xFF000000L)
        8 -> hex.toLongOrNull(16)
        else -> null
    } ?: return Color.Gray
    return Color(argb)
}
```

- [ ] **Step 4: 통과를 확인한다**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.ui.theme.ColorParsingTest"`

Expected: PASS, 5개 테스트 전부.

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/theme/Color.kt app/src/test/java/com/nemuria/miya/ui/theme/ColorParsingTest.kt
git commit -m "refactor: hex 파서를 순수 Kotlin으로 교체해 단위 테스트 가능하게 함"
```

---

### Task 2: 색 슬롯 이름 기계적 치환

동작 변화 0인 순수 리네임이다. 컴파일러가 누락을 전부 잡는다. 뒤 작업들이 새 이름 위에서 이뤄지도록 먼저 한다.

**Files:** `MiyaTheme.colors`를 쓰는 모든 파일 (20개). 발생 횟수 순:
`ui/theme/Theme.kt`(39), `ui/alarm/AlarmEditPage.kt`(31), `ui/schedule/ScheduleScreen.kt`(27), `ui/alarm/AlarmScreen.kt`(19), `ui/theme/ThemeManager.kt`(16), `ui/components/SoftComponents.kt`(13), `ui/home/HomeScreen.kt`(11), `ui/permission/AlarmPermissionDialog.kt`(7), `ui/shop/ShopScreen.kt`(6), `ui/alarm/AlarmItem.kt`(5), `ui/onboarding/CoachMarkOverlay.kt`(4), `ui/login/LoginScreen.kt`(4), `ui/login/EmailAuthScreen.kt`(4), `domain/model/Models.kt`(4), `ui/shop/CodeRedeemDialog.kt`(3), `ui/profile/ProfileScreen.kt`(3), `ui/alarm/AlarmTitleCard.kt`(3), `ui/components/BottomBar.kt`(2), `ui/components/GothicComponents.kt`(1), `ui/alarm/AlarmActivity.kt`(1)

**Interfaces:**
- Consumes: 없음
- Produces: `MiyaColors`의 필드명이 `surface`, `surfaceMuted`, `ink`, `inkMuted`로 바뀐다. `background`, `primary`, `secondary`, `onSurfaceB`는 이 태스크에서 그대로 둔다.

- [ ] **Step 1: `ThemeManager.kt`를 뺀 나머지를 치환한다**

**`ThemeManager.kt`는 반드시 제외한다.** 그 파일의 `toThemeModeColors()`는 `this["surfaceA"]`, `this["surfaceB"]`, `this["neutral"]`처럼 **Firestore 필드명을 문자열 리터럴로** 들고 있어서, 무턱대고 치환하면 테마 색을 못 읽게 된다. 리네임은 코드 식별자에만 적용해야 한다.

네 쌍을 이 순서로 치환한다. **`onSurfaceA`를 `surfaceA`보다 먼저** 해야 `onSurfaceA`가 `onsurface`로 깨지지 않는다.

```bash
FILES=$(grep -rl "onSurfaceA\|surfaceA\|surfaceB\|neutral" app/src/main/java --include=*.kt \
        | grep -v "ui/theme/ThemeManager.kt")
sed -i 's/\bonSurfaceAHex\b/inkHex/g; s/\bonSurfaceA\b/ink/g' $FILES
sed -i 's/\bsurfaceAHex\b/surfaceHex/g; s/\bsurfaceA\b/surface/g' $FILES
sed -i 's/\bsurfaceBHex\b/surfaceMutedHex/g; s/\bsurfaceB\b/surfaceMuted/g' $FILES
sed -i 's/\bneutralHex\b/inkMutedHex/g; s/\bneutral\b/inkMuted/g' $FILES
```

`onSurfaceB`/`onSurfaceBHex`는 `\bsurfaceB\b` 단어 경계에 걸리지 않으므로 그대로 남는다 — 의도한 대로다. Task 4에서 제거한다.

- [ ] **Step 1b: `ThemeManager.kt`는 손으로 고친다**

`ThemeModeColors` 생성자의 **이름 붙은 인자만** 바꾸고, 대괄호 안 문자열 리터럴은 **그대로 둔다**. `toThemeModeColors()` 본문이 이렇게 되어야 한다:

```kotlin
        private fun Map<*, *>.toThemeModeColors(): ThemeModeColors {
            val bg = this["background"] as? String ?: "#FFFFFF"
            val surfaceA = this["surfaceA"] as? String ?: bg
            val onSurfaceA = this["onSurfaceA"] as? String ?: "#1A1A1A"

            return ThemeModeColors(
                backgroundHex = bg,
                surfaceHex = surfaceA,
                inkHex = onSurfaceA,
                // 강조 카드가 없으면 일반 카드색(surfaceA)을 따라감
                surfaceMutedHex = this["surfaceB"] as? String ?: surfaceA,
                // 강조 텍스트가 없으면 일반 텍스트색(onSurfaceA)을 따라감
                onSurfaceBHex = this["onSurfaceB"] as? String ?: onSurfaceA,
                inkMutedHex = this["neutral"] as? String ?: "#9A9A9A",
            )
        }
```

지역 변수 `surfaceA`/`onSurfaceA`는 곧 사라질 코드이므로 그대로 둔다. Task 5에서 이 함수 전체가 없어진다.

- [ ] **Step 2: 상수 이름도 맞춘다**

`Color.kt`의 팔레트 상수는 `Lavender*` 접두사인데 실제로는 라벤더가 아니다(그레이+연갈색). Task 3에서 통째로 다시 쓰므로 **여기서는 손대지 않는다**.

`Theme.kt`의 `MiyaColors` 선언이 새 이름을 갖는지 확인한다:

Run: `grep -n "val surface\|val ink\|val background\|val primary" app/src/main/java/com/nemuria/miya/ui/theme/Theme.kt`

Expected: `val surface`, `val surfaceMuted`, `val ink`, `val inkMuted`가 보인다.

- [ ] **Step 3: 컴파일과 기존 테스트를 확인한다**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

Expected: `BUILD SUCCESSFUL`. 실패하면 `sed`가 못 잡은 참조가 있는 것이니 에러 메시지의 파일·행을 직접 고친다.

- [ ] **Step 4: 잔재가 없는지 확인한다**

Run: `grep -rn "surfaceA\|onSurfaceA\|\bsurfaceB\b\|colors\.neutral" app/src/main/java --include=*.kt`

Expected: 출력 없음.

- [ ] **Step 5: 커밋**

```bash
git add -A app/src/main/java
git commit -m "refactor: 색 슬롯 이름을 역할이 드러나게 변경 (surfaceA->surface, onSurfaceA->ink, surfaceB->surfaceMuted, neutral->inkMuted)"
```

---

### Task 3: 고정 팔레트 + 파생 규칙 (핵심)

색 조립을 순수 함수로 분리한다. 이 태스크가 끝나도 아직 아무도 이 함수를 쓰지 않는다 — 배선은 Task 4·5·6에서 한다.

**Files:**
- Rewrite: `app/src/main/java/com/nemuria/miya/ui/theme/Color.kt`
- Create: `app/src/main/java/com/nemuria/miya/ui/theme/MiyaColors.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/theme/Theme.kt` (`MiyaColors` 데이터 클래스와 `MiyaDefault*` 상수를 새 파일로 옮김)
- Test: `app/src/test/java/com/nemuria/miya/ui/theme/MiyaColorsTest.kt` (신규)

**Interfaces:**
- Consumes: `String.toColor()` (Task 1)
- Produces:
  - `data class MiyaColors(background, surface, surfaceMuted, ink, inkMuted, primary, secondary, onPrimary)` — 전부 `androidx.compose.ui.graphics.Color`
  - `fun buildMiyaColors(primary: Color, isDark: Boolean): MiyaColors`
  - `const val DefaultPrimaryLightHex = "#C5A059"`, `const val DefaultPrimaryDarkHex = "#D9B978"`
  - `val MiyaDefaultColors: MiyaColors`, `val MiyaDefaultDarkColors: MiyaColors`

- [ ] **Step 1: 실패하는 테스트를 쓴다**

`app/src/test/java/com/nemuria/miya/ui/theme/MiyaColorsTest.kt`:

```kotlin
package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MiyaColorsTest {

    private fun Color.channels(): Triple<Int, Int, Int> {
        val argb = toArgb()
        return Triple((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
    }

    /** 부동소수 왕복 때문에 채널당 ±2까지 허용한다. */
    private fun assertColorNear(expectedHex: String, actual: Color) {
        val (er, eg, eb) = expectedHex.toColor().channels()
        val (ar, ag, ab) = actual.channels()
        val ok = abs(er - ar) <= 2 && abs(eg - ag) <= 2 && abs(eb - ab) <= 2
        assertTrue("기대 $expectedHex, 실제 ($ar,$ag,$ab)", ok)
    }

    @Test
    fun `고정 중성 상수는 기존 기본 팔레트를 그대로 승계한다`() {
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertEquals("#F5F5F5".toColor().toArgb(), light.background.toArgb())
        assertEquals("#FFFFFF".toColor().toArgb(), light.surface.toArgb())
        assertEquals("#EDEBE8".toColor().toArgb(), light.surfaceMuted.toArgb())
        assertEquals("#3A3632".toColor().toArgb(), light.ink.toArgb())
        assertEquals("#9C9892".toColor().toArgb(), light.inkMuted.toArgb())

        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertEquals("#1A1A1A".toColor().toArgb(), dark.background.toArgb())
        assertEquals("#242424".toColor().toArgb(), dark.surface.toArgb())
        assertEquals("#2E2C29".toColor().toArgb(), dark.surfaceMuted.toArgb())
        assertEquals("#EDEBE8".toColor().toArgb(), dark.ink.toArgb())
        assertEquals("#8A8680".toColor().toArgb(), dark.inkMuted.toArgb())
    }

    @Test
    fun `primary는 넘긴 값을 그대로 쓴다`() {
        val c = buildMiyaColors("#800101".toColor(), isDark = false)
        assertEquals("#800101".toColor().toArgb(), c.primary.toArgb())
    }

    @Test
    fun `secondary는 기본 primary에서 기존 값과 같은 계열로 파생된다`() {
        // lerp(#C5A059, #F5F5F5, 0.22) — 손으로 고르던 #D9BE84와 같은 계열
        assertColorNear("#D0B37B", buildMiyaColors(DefaultPrimaryLightHex.toColor(), false).secondary)
        // lerp(#D9B978, #1A1A1A, 0.22) — 손으로 고르던 #C9A66B와 같은 계열
        assertColorNear("#AF9663", buildMiyaColors(DefaultPrimaryDarkHex.toColor(), true).secondary)
    }

    @Test
    fun `secondary는 라이트에서 밝아지고 다크에서 어두워진다`() {
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertTrue("라이트에선 바탕 쪽으로 밝아져야 한다", light.secondary.red > light.primary.red)

        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertTrue("다크에선 바탕 쪽으로 가라앉아야 한다", dark.secondary.red < dark.primary.red)
    }

    @Test
    fun `onPrimary는 기존 동작을 재현한다`() {
        // 라이트 primary #C5A059 는 휘도 0.38 -> 흰 글자
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertEquals(Color.White.toArgb(), light.onPrimary.toArgb())

        // 다크 primary #D9B978 은 휘도 0.51 -> 어두운 글자
        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertEquals(dark.ink.toArgb(), dark.onPrimary.toArgb())
    }

    @Test
    fun `어두운 primary를 골라도 그 위 글자는 흰색이 된다`() {
        val c = buildMiyaColors("#800101".toColor(), isDark = false)
        assertEquals(Color.White.toArgb(), c.onPrimary.toArgb())
    }

    @Test
    fun `기본 상수는 기본 primary로 만든 것과 같다`() {
        assertEquals(
            buildMiyaColors(DefaultPrimaryLightHex.toColor(), false).primary.toArgb(),
            MiyaDefaultColors.primary.toArgb(),
        )
        assertEquals(
            buildMiyaColors(DefaultPrimaryDarkHex.toColor(), true).primary.toArgb(),
            MiyaDefaultDarkColors.primary.toArgb(),
        )
    }
}
```

- [ ] **Step 2: 실패를 확인한다**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.ui.theme.MiyaColorsTest"`

Expected: 컴파일 실패. `buildMiyaColors`, `DefaultPrimaryLightHex`, `surfaceMuted` 등이 없다.

- [ ] **Step 3: `Color.kt`를 고정 팔레트로 다시 쓴다**

`app/src/main/java/com/nemuria/miya/ui/theme/Color.kt` 전체:

```kotlin
package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color

// =================================================================
// 고정 중성 팔레트
//
// 테마가 바꾸는 것은 강조색(primary) 하나뿐이다. 바탕과 글자색은
// 모든 테마가 공유한다. 값은 기존 기본 팔레트를 그대로 승계한 것이다.
// =================================================================

val MiyaLightBackground = Color(0xFFF5F5F5)
val MiyaLightSurface = Color(0xFFFFFFFF)
val MiyaLightSurfaceMuted = Color(0xFFEDEBE8)
val MiyaLightInk = Color(0xFF3A3632)
val MiyaLightInkMuted = Color(0xFF9C9892)

val MiyaDarkBackground = Color(0xFF1A1A1A)
val MiyaDarkSurface = Color(0xFF242424)
val MiyaDarkSurfaceMuted = Color(0xFF2E2C29)
val MiyaDarkInk = Color(0xFFEDEBE8)
val MiyaDarkInkMuted = Color(0xFF8A8680)

/** 테마 문서에 primary가 없을 때 쓰는 기본 강조색 (연갈색). */
const val DefaultPrimaryLightHex = "#C5A059"
const val DefaultPrimaryDarkHex = "#D9B978"

/**
 * hex 문자열("#FFD700" 또는 "#AAFFD700")을 Compose [Color]로 변환한다.
 * 파싱에 실패하면 [Color.Gray]를 돌려준다.
 *
 * android.graphics.Color.parseColor를 쓰지 않는다 — 순수 Kotlin이라야
 * JVM 단위 테스트에서 색 파생 규칙을 검증할 수 있다.
 */
fun String.toColor(): Color {
    val hex = trim().removePrefix("#")
    val argb = when (hex.length) {
        6 -> hex.toLongOrNull(16)?.or(0xFF000000L)
        8 -> hex.toLongOrNull(16)
        else -> null
    } ?: return Color.Gray
    return Color(argb)
}
```

- [ ] **Step 4: `MiyaColors.kt`를 새로 만든다**

`app/src/main/java/com/nemuria/miya/ui/theme/MiyaColors.kt`:

```kotlin
package com.nemuria.miya.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 앱이 쓰는 색 슬롯 여덟 개.
 *
 * 이 중 사람이 값을 정하는 것은 [primary] 하나뿐이다.
 * 나머지는 고정 상수이거나 primary에서 파생된다 — [buildMiyaColors] 참고.
 */
@Immutable
data class MiyaColors(
    /** 화면 바탕 */
    val background: Color,
    /** 카드 바탕 */
    val surface: Color,
    /** 입력필드·선택칩·구분선 바탕 */
    val surfaceMuted: Color,
    /** 본문 글자 */
    val ink: Color,
    /** 보조 글자 */
    val inkMuted: Color,
    /** 브랜드 강조색 — 테마가 정하는 유일한 값 */
    val primary: Color,
    /** 약한 강조 (✦ 장식, 아이콘 tint) — primary에서 파생 */
    val secondary: Color,
    /** primary 위에 얹는 글자·아이콘 색 — primary에서 파생 */
    val onPrimary: Color,
)

/** secondary를 만들 때 primary를 바탕 쪽으로 섞는 비율. */
private const val SECONDARY_BLEND_RATIO = 0.22f

/** 이 휘도를 넘는 primary 위에는 어두운 글자를, 아래면 흰 글자를 얹는다. */
private const val ON_PRIMARY_LUMINANCE_THRESHOLD = 0.5f

/**
 * 두 색을 sRGB 공간에서 채널별로 선형 보간한다.
 *
 * androidx.compose.ui.graphics.lerp는 Oklab 공간에서 보간하므로 쓰지 않는다 —
 * 여기서는 결과가 예측 가능하고 테스트로 고정할 수 있어야 한다.
 */
private fun blend(from: Color, to: Color, ratio: Float) = Color(
    red = from.red + (to.red - from.red) * ratio,
    green = from.green + (to.green - from.green) * ratio,
    blue = from.blue + (to.blue - from.blue) * ratio,
)

/**
 * 강조색 하나와 모드에서 여덟 슬롯을 조립한다.
 *
 * secondary는 primary를 그 모드의 바탕 쪽으로 [SECONDARY_BLEND_RATIO]만큼 섞는다.
 * 라이트에서는 연해지고 다크에서는 가라앉는데, 손으로 고르던 팔레트가
 * 하던 일과 같다.
 *
 * onPrimary는 primary의 휘도로 정한다. 어두운 강조색을 골라도 그 위 글자가
 * 읽힌다 — 예전에는 background를 이 자리에 쓰고 있어서 깨지던 부분이다.
 */
fun buildMiyaColors(primary: Color, isDark: Boolean): MiyaColors {
    val background = if (isDark) MiyaDarkBackground else MiyaLightBackground
    val ink = if (isDark) MiyaDarkInk else MiyaLightInk
    return MiyaColors(
        background = background,
        surface = if (isDark) MiyaDarkSurface else MiyaLightSurface,
        surfaceMuted = if (isDark) MiyaDarkSurfaceMuted else MiyaLightSurfaceMuted,
        ink = ink,
        inkMuted = if (isDark) MiyaDarkInkMuted else MiyaLightInkMuted,
        primary = primary,
        secondary = blend(primary, background, SECONDARY_BLEND_RATIO),
        onPrimary = if (primary.luminance() > ON_PRIMARY_LUMINANCE_THRESHOLD) ink else Color.White,
    )
}

val MiyaDefaultColors = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
val MiyaDefaultDarkColors = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
```

- [ ] **Step 5: `Theme.kt`에서 옮겨간 선언들을 지운다**

`Theme.kt`에서 `MiyaColors` 데이터 클래스(19-29행 근방), `ThemeModeColors.toMiyaColors` 확장(31-44행 근방), `MiyaDefaultColors`/`MiyaDefaultDarkColors`(46-66행 근방)를 삭제한다. `import com.nemuria.miya.domain.model.ThemeModeColors`도 지운다. `LocalMiyaColors`, `MiyaTheme` composable, `MiyaTheme` object는 남긴다.

이 시점에 `Theme.kt`의 `MiyaTheme` composable은 아직 `onSurfaceB`를 참조해 컴파일이 깨진다 — Task 4에서 고친다. 그러므로 **이 태스크에서는 테스트만 돌린다**.

- [ ] **Step 6: 테스트 통과를 확인한다**

Run: `./gradlew :app:testDebugUnitTest --tests "com.nemuria.miya.ui.theme.MiyaColorsTest" --tests "com.nemuria.miya.ui.theme.ColorParsingTest"`

Expected: PASS. 컴파일이 `Theme.kt`의 `onSurfaceB` 때문에 깨지면 Step 5를 다시 보고, Task 4를 먼저 끝낸 뒤 이 테스트를 돌린다.

- [ ] **Step 7: 커밋**

```bash
git add app/src/main/java/com/nemuria/miya/ui/theme/ app/src/test/java/com/nemuria/miya/ui/theme/MiyaColorsTest.kt
git commit -m "feat: 고정 중성 팔레트와 primary 파생 규칙(buildMiyaColors) 도입"
```

---

### Task 4: `onSurfaceB` 제거와 `onPrimary` 배선

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/ui/theme/Theme.kt`
- Modify (onSurfaceB → ink, 7곳): `ui/components/SoftComponents.kt:220`, `ui/home/HomeScreen.kt:299`, `ui/login/LoginScreen.kt:199`, `ui/onboarding/CoachMarkOverlay.kt:102`, `ui/permission/AlarmPermissionDialog.kt:167`, `ui/permission/AlarmPermissionDialog.kt:168`, `ui/schedule/ScheduleScreen.kt:762`
- Modify (background → onPrimary, 11곳): `ui/alarm/AlarmActivity.kt:106`, `ui/alarm/AlarmEditPage.kt:882`, `ui/login/EmailAuthScreen.kt:226`, `ui/login/LoginScreen.kt:179`, `ui/onboarding/CoachMarkOverlay.kt:123`, `ui/permission/AlarmPermissionDialog.kt:127`, `ui/shop/CodeRedeemDialog.kt:41`, `ui/shop/CodeRedeemDialog.kt:68`, `ui/shop/CodeRedeemDialog.kt:70`, `ui/shop/ShopScreen.kt:265`, `ui/shop/ShopScreen.kt:288`

**Interfaces:**
- Consumes: `MiyaColors`, `buildMiyaColors` (Task 3)
- Produces: `MiyaColors`에 `onSurfaceB`가 없다. `MiyaTheme` composable은 아직 `lightColors`/`darkColors: MiyaColors`를 받는다 (Task 5에서 바뀜).

- [ ] **Step 1: `onSurfaceB` 참조 7곳을 `ink`로 바꾼다**

```bash
sed -i 's/\bonSurfaceB\b/ink/g' \
  app/src/main/java/com/nemuria/miya/ui/components/SoftComponents.kt \
  app/src/main/java/com/nemuria/miya/ui/home/HomeScreen.kt \
  app/src/main/java/com/nemuria/miya/ui/login/LoginScreen.kt \
  app/src/main/java/com/nemuria/miya/ui/onboarding/CoachMarkOverlay.kt \
  app/src/main/java/com/nemuria/miya/ui/permission/AlarmPermissionDialog.kt \
  app/src/main/java/com/nemuria/miya/ui/schedule/ScheduleScreen.kt
```

- [ ] **Step 2: primary 위 글자색 11곳을 `onPrimary`로 바꾼다**

각 지점을 열어 **컨테이너 색이 정말 `primary`인지 확인한 뒤** 바꾼다. `contentColor = colors.background`가 primary 버튼이 아니라 일반 Surface에 붙어 있으면 그대로 둔다. 예:

`ui/shop/ShopScreen.kt:265` — 컨테이너가 `color = colors.primary`인 Surface 안이므로 대상이다:

```kotlin
Text("무료로 받기", color = colors.onPrimary, fontWeight = FontWeight.Bold)
```

`ui/shop/ShopScreen.kt:288`도 같은 형태다:

```kotlin
Text("적용", color = colors.onPrimary, fontWeight = FontWeight.Bold)
```

- [ ] **Step 3: `Theme.kt`의 애니메이션 슬롯을 새 이름에 맞춘다**

`MiyaTheme` composable 안의 `animatedColors` 블록을 대체:

```kotlin
    val animatedColors = MiyaColors(
        background = animateColorAsState(targetColors.background, tween(600), label = "bg").value,
        surface = animateColorAsState(targetColors.surface, tween(600), label = "surface").value,
        surfaceMuted = animateColorAsState(targetColors.surfaceMuted, tween(600), label = "surfaceMuted").value,
        ink = animateColorAsState(targetColors.ink, tween(600), label = "ink").value,
        inkMuted = animateColorAsState(targetColors.inkMuted, tween(600), label = "inkMuted").value,
        primary = animateColorAsState(targetColors.primary, tween(600), label = "primary").value,
        secondary = animateColorAsState(targetColors.secondary, tween(600), label = "secondary").value,
        onPrimary = animateColorAsState(targetColors.onPrimary, tween(600), label = "onPrimary").value,
    )
```

같은 파일의 `colorScheme` 블록에서 `surface = animatedColors.surfaceA` → `surface = animatedColors.surface`, `onSurface = animatedColors.onSurfaceA` → `onSurface = animatedColors.ink`로 맞추고, `onPrimary = animatedColors.onPrimary`를 추가한다:

```kotlin
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = animatedColors.primary,
            onPrimary = animatedColors.onPrimary,
            secondary = animatedColors.secondary,
            background = animatedColors.background,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
        )
    } else {
        lightColorScheme(
            primary = animatedColors.primary,
            onPrimary = animatedColors.onPrimary,
            secondary = animatedColors.secondary,
            background = animatedColors.background,
            surface = animatedColors.surface,
            onSurface = animatedColors.ink,
        )
    }
```

`MiyaTheme` object의 `switchColors`에서 `checkedThumbColor = colors.surfaceA` → `colors.surface`로 맞춘다.

- [ ] **Step 4: 컴파일과 테스트를 확인한다**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

Expected: `BUILD SUCCESSFUL`. `onSurfaceB` 관련 에러가 남으면 놓친 참조가 있는 것이다.

- [ ] **Step 5: 잔재를 확인한다**

Run: `grep -rn "onSurfaceB" app/src/main/java --include=*.kt`

Expected: 출력 없음.

- [ ] **Step 6: 커밋**

```bash
git add -A app/src/main/java
git commit -m "feat: onSurfaceB 제거하고 primary 위 글자색을 onPrimary로 분리"
```

---

### Task 5: 도메인 모델 · ThemeManager · Repository 스키마 전환

**Files:**
- Modify: `app/src/main/java/com/nemuria/miya/domain/model/Models.kt:47-63`
- Rewrite: `app/src/main/java/com/nemuria/miya/ui/theme/ThemeManager.kt`
- Modify: `app/src/main/java/com/nemuria/miya/ui/theme/Theme.kt` (`MiyaTheme` 시그니처)
- Modify: `app/src/main/java/com/nemuria/miya/MainActivity.kt:55-64`
- Modify: `app/src/main/java/com/nemuria/miya/data/repository/ThemeRepositoryImpl.kt` (갤러리 카드의 `primary` 읽기)

**Interfaces:**
- Consumes: `buildMiyaColors` (Task 3), `MiyaColors` (Task 4)
- Produces:
  - `data class StreamerTheme(primaryLightHex: String, primaryDarkHex: String, fontType: MiyaFontType, mainImageUrl: String?)`
  - `ThemeManager.currentPrimaryLightHex: StateFlow<String>`, `currentPrimaryDarkHex: StateFlow<String>`
  - `@Composable fun MiyaTheme(primaryLightHex: String, primaryDarkHex: String, fontType: MiyaFontType, content: @Composable () -> Unit)`
  - `ThemeModeColors` 삭제

- [ ] **Step 1: 도메인 모델을 줄인다**

`Models.kt`의 `ThemeModeColors`(47-54행)를 삭제하고 `StreamerTheme`(56-63행)를 대체:

```kotlin
data class StreamerTheme(
    val primaryLightHex: String,
    val primaryDarkHex: String,
    val fontType: MiyaFontType = MiyaFontType.DEFAULT,
    val mainImageUrl: String? = null,
)
```

- [ ] **Step 2: `ThemeManager`를 다시 쓴다**

색 조립을 들어내고 hex 2개만 들고 있게 한다. Task 2의 리네임으로 남아 있던 `toThemeModeColors` 확장 함수도 함께 사라진다. 아래 세 부분을 바꾼다.

상태 선언 — `_currentLightColors`/`_currentDarkColors`를 대체:

```kotlin
        private val _currentPrimaryLightHex = MutableStateFlow(
            prefs.getString(KEY_PRIMARY_LIGHT, DefaultPrimaryLightHex) ?: DefaultPrimaryLightHex,
        )
        val currentPrimaryLightHex: StateFlow<String> = _currentPrimaryLightHex.asStateFlow()

        private val _currentPrimaryDarkHex = MutableStateFlow(
            prefs.getString(KEY_PRIMARY_DARK, DefaultPrimaryDarkHex) ?: DefaultPrimaryDarkHex,
        )
        val currentPrimaryDarkHex: StateFlow<String> = _currentPrimaryDarkHex.asStateFlow()
```

스냅샷 리스너 — `observeAppliedTheme`의 `addSnapshotListener` 본문 전체를 대체. 진단용 `Log` 호출도 여기서 함께 사라진다:

```kotlin
                .addSnapshotListener { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    // 구 스키마(primary 단일 필드) 문서도 그대로 읽힌다.
                    val light = doc.getString("primaryLight")
                        ?: doc.getString("primary")
                        ?: DefaultPrimaryLightHex
                    val dark = doc.getString("primaryDark") ?: light
                    updateTheme(
                        StreamerTheme(
                            primaryLightHex = light,
                            primaryDarkHex = dark,
                            fontType = doc.getString("fontType").toMiyaFontType(),
                            mainImageUrl = doc.getString("mainImage"),
                        ),
                    )
                }
```

`updateTheme`와 캐시 저장:

```kotlin
        fun updateTheme(theme: StreamerTheme) {
            _currentPrimaryLightHex.value = theme.primaryLightHex
            _currentPrimaryDarkHex.value = theme.primaryDarkHex
            _currentFontType.value = theme.fontType
            _currentMainImageUrl.value = theme.mainImageUrl
            saveThemeToCache(theme)
        }

        private fun saveThemeToCache(theme: StreamerTheme) {
            prefs.edit().apply {
                putString(KEY_PRIMARY_LIGHT, theme.primaryLightHex)
                putString(KEY_PRIMARY_DARK, theme.primaryDarkHex)
                putString(KEY_FONT_TYPE, theme.fontType.name)
                putString(KEY_MAIN_IMAGE, theme.mainImageUrl)
                apply()
            }
        }
```

`companion object`에 키를 추가하고 `TAG`를 지운다:

```kotlin
            private const val KEY_PRIMARY_LIGHT = "primaryLight"
            private const val KEY_PRIMARY_DARK = "primaryDark"
```

쓰지 않게 된 import(`android.util.Log`, `ThemeModeColors`, `MiyaColors` 관련)를 정리한다. `setAppliedTheme`의 `Log.d` 한 줄도 지운다.

- [ ] **Step 3: `MiyaTheme` composable이 hex를 받게 한다**

`Theme.kt`의 시그니처와 첫 두 줄을 대체:

```kotlin
@Composable
fun MiyaTheme(
    primaryLightHex: String = DefaultPrimaryLightHex,
    primaryDarkHex: String = DefaultPrimaryDarkHex,
    fontType: MiyaFontType = MiyaFontType.DEFAULT,
    content: @Composable () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val targetColors = if (isDark) {
        buildMiyaColors(primaryDarkHex.toColor(), isDark = true)
    } else {
        buildMiyaColors(primaryLightHex.toColor(), isDark = false)
    }
```

이후의 `animatedColors`·`colorScheme`·`CompositionLocalProvider` 블록은 Task 4에서 고친 그대로 둔다.

- [ ] **Step 4: `MainActivity` 배선을 바꾼다**

`MainActivity.kt`의 `setContent` 첫 부분을 대체:

```kotlin
            val primaryLightHex by themeManager.currentPrimaryLightHex.collectAsState()
            val primaryDarkHex by themeManager.currentPrimaryDarkHex.collectAsState()
            val currentFontType by themeManager.currentFontType.collectAsState()

            MiyaTheme(
                primaryLightHex = primaryLightHex,
                primaryDarkHex = primaryDarkHex,
                fontType = currentFontType,
            ) {
```

바로 위에 있던 `val colors = MiyaTheme.colors` 한 줄은 `MiyaTheme` 블록 **바깥**이라 `LocalMiyaColors` 기본값만 읽는 죽은 코드다 — 지운다. 블록 안쪽의 `val colors = MiyaTheme.colors`는 남긴다.

`ui/alarm/AlarmActivity.kt`에도 `MiyaTheme(` 호출이 있으면 같은 방식으로 맞춘다.

Run: `grep -rn "MiyaTheme(" app/src/main/java --include=*.kt`

- [ ] **Step 5: 갤러리 카드의 색 읽기를 바꾼다**

`ThemeRepositoryImpl.kt`의 `allThemesShared` 안 `primaryHex` 줄과 `redeemCode`의 같은 줄을 대체:

```kotlin
                        primaryHex = doc.getString("primaryLight")
                            ?: doc.getString("primary")
                            ?: DefaultPrimaryLightHex,
```

`import com.nemuria.miya.ui.theme.DefaultPrimaryLightHex`를 추가한다. **언락 관련 `Log` 호출은 그대로 둔다.**

- [ ] **Step 6: 컴파일과 테스트를 확인한다**

Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: 커밋**

```bash
git add -A app/src/main/java
git commit -m "feat: 테마 스키마를 primaryLight/primaryDark로 전환하고 ThemeManager에서 색 조립 분리"
```

---

### Task 6: 관리자 웹

**Files:**
- Modify: `admin/src/themes/types.ts`
- Modify: `admin/src/themes/ThemeEditPage.tsx`
- Modify: `admin/src/themes/ThemePreview.tsx`
- Modify: `admin/src/themes/ThemeListPage.tsx:50-51`

**Interfaces:**
- Consumes: Task 5의 Firestore 스키마 (`primaryLight`, `primaryDark`)
- Produces: 관리자가 색 2개만 고르는 편집 화면

- [ ] **Step 1: 타입을 줄인다**

`admin/src/themes/types.ts` 전체:

```ts
export interface ThemeDoc {
  id: string
  name: string
  mainImage?: string
  fontType: 'GOTHIC' | 'DEFAULT'
  primaryLight: string
  primaryDark: string
  unlockMethod?: 'code'
  isDefault: boolean
  order: number
}

export const EMPTY_THEME: Omit<ThemeDoc, 'id'> = {
  name: '',
  fontType: 'DEFAULT',
  primaryLight: '#C5A059',
  primaryDark: '#D9B978',
  isDefault: false,
  order: 0,
}
```

- [ ] **Step 2: 편집 화면에서 모드별 패널을 걷어낸다**

`ThemeEditPage.tsx`에서:
- `MODE_KEYS` 상수와 `setMode` 함수를 삭제
- `import { EMPTY_THEME, type ThemeDoc, type ThemeModeColors }` → `import { EMPTY_THEME, type ThemeDoc }`
- "라이트 모드"·"다크 모드" 두 `<div className="panel">` 블록을 통째로 삭제
- "브랜드 컬러" 패널을 대체:

```tsx
          <div className="panel">
            <p className="panel-title">강조 컬러</p>
            <div className="swatch-grid">
              <ColorPickerField
                label="primaryLight (라이트 모드)"
                value={theme.primaryLight}
                onChange={(hex) => setTheme({ ...theme, primaryLight: hex })}
              />
              <ColorPickerField
                label="primaryDark (다크 모드)"
                value={theme.primaryDark}
                onChange={(hex) => setTheme({ ...theme, primaryDark: hex })}
              />
            </div>
            <p className="hint">
              바탕과 글자색은 모든 테마가 공유합니다. 테마가 정하는 색은 이 둘뿐입니다.
            </p>
          </div>
```

- [ ] **Step 3: 미리보기를 앱과 같은 규칙으로 다시 쓴다**

`admin/src/themes/ThemePreview.tsx` 전체:

```tsx
import type { ThemeDoc } from './types'

interface ThemePreviewProps {
  theme: Omit<ThemeDoc, 'id'>
}

/** 앱의 buildMiyaColors와 같은 고정 팔레트. */
const NEUTRALS = {
  light: {
    background: '#F5F5F5',
    surface: '#FFFFFF',
    surfaceMuted: '#EDEBE8',
    ink: '#3A3632',
    inkMuted: '#9C9892',
  },
  dark: {
    background: '#1A1A1A',
    surface: '#242424',
    surfaceMuted: '#2E2C29',
    ink: '#EDEBE8',
    inkMuted: '#8A8680',
  },
} as const

const SECONDARY_BLEND_RATIO = 0.22
const ON_PRIMARY_LUMINANCE_THRESHOLD = 0.5

function channels(hex: string): [number, number, number] {
  const h = hex.trim().replace(/^#/, '')
  if (h.length !== 6 || !/^[0-9a-f]{6}$/i.test(h)) return [128, 128, 128]
  return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16)]
}

function toHex(rgb: [number, number, number]): string {
  return '#' + rgb.map((v) => Math.round(v).toString(16).padStart(2, '0')).join('')
}

/** 앱의 blend()와 같다 — sRGB 채널별 선형 보간. */
function blend(from: string, to: string, ratio: number): string {
  const a = channels(from)
  const b = channels(to)
  return toHex([0, 1, 2].map((i) => a[i] + (b[i] - a[i]) * ratio) as [number, number, number])
}

/** 앱의 Color.luminance()와 같다 — WCAG 상대 휘도. */
function luminance(hex: string): number {
  const [r, g, b] = channels(hex).map((v) => {
    const c = v / 255
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function buildColors(primary: string, mode: 'light' | 'dark') {
  const base = NEUTRALS[mode]
  return {
    ...base,
    primary,
    secondary: blend(primary, base.background, SECONDARY_BLEND_RATIO),
    onPrimary: luminance(primary) > ON_PRIMARY_LUMINANCE_THRESHOLD ? base.ink : '#FFFFFF',
  }
}

/**
 * 테마가 정하는 색은 primaryLight·primaryDark 둘뿐이다.
 * 나머지 슬롯은 앱과 동일한 규칙으로 여기서 계산해 보여준다 —
 * 관리자가 저장 전에 실제 결과를 그대로 볼 수 있어야 한다.
 */
export function ThemePreview({ theme }: ThemePreviewProps) {
  const modes = [
    { key: 'light' as const, label: 'LIGHT', primary: theme.primaryLight },
    { key: 'dark' as const, label: 'DARK', primary: theme.primaryDark },
  ]

  return (
    <div className="preview">
      <div
        className="preview-art"
        style={{
          backgroundImage: theme.mainImage ? `url(${theme.mainImage})` : undefined,
          backgroundColor: theme.mainImage ? undefined : theme.primaryLight,
        }}
      />
      <div className="preview-split">
        {modes.map(({ key, label, primary }) => {
          const c = buildColors(primary, key)
          return (
            <div key={key} className="preview-half" style={{ background: c.background }}>
              <div className="preview-mode" style={{ color: c.inkMuted }}>
                {label}
              </div>
              <div className="preview-body">
                <div className="preview-card" style={{ background: c.surface, color: c.ink }}>
                  <div className="preview-clock">07:00</div>
                  <div className="preview-label">{theme.name || '테마 이름'}</div>
                  <div className="preview-voice" style={{ background: c.surfaceMuted, color: c.ink }}>
                    <span aria-hidden="true" style={{ color: c.secondary }}>
                      ▶
                    </span>
                    아침 인사
                  </div>
                  <div
                    className="preview-cta"
                    style={{ background: c.primary, color: c.onPrimary }}
                  >
                    적용
                  </div>
                </div>
              </div>
            </div>
          )
        })}
      </div>
      <div className="preview-tokens">
        {modes.map(({ key, label, primary }) => {
          const c = buildColors(primary, key)
          return (
            <div className="preview-token" key={key}>
              <i style={{ background: c.primary }} />
              <b>{label} PRIMARY</b>
              <em>{primary}</em>
              <i style={{ background: c.secondary }} />
              <b>SECONDARY</b>
              <em>{c.secondary}</em>
            </div>
          )
        })}
      </div>
    </div>
  )
}
```

`.preview-cta` 스타일을 `admin/src/App.css`에 추가한다:

```css
.preview-cta {
  margin-top: 10px;
  padding: 6px 0;
  border-radius: 999px;
  text-align: center;
  font-size: 11px;
  font-weight: 700;
}
```

- [ ] **Step 4: 목록 화면의 색 점을 고친다**

`ThemeListPage.tsx:50-51`을 대체:

```tsx
                <span style={{ background: theme.primaryLight }} />
                <span style={{ background: theme.primaryDark }} />
```

- [ ] **Step 5: 타입 체크와 빌드를 확인한다**

Run: `cd admin && npm run build`

Expected: 성공. `ThemeModeColors`·`lightTheme`·`secondary` 참조가 남아 있으면 TypeScript가 잡는다.

- [ ] **Step 6: 커밋**

```bash
cd .. && git add admin/
git commit -m "feat: 관리자 웹 테마 편집을 강조 컬러 2개로 축소하고 미리보기를 앱 규칙에 맞춤"
```

---

### Task 7: 실기기 확인

**Files:** 없음 (검증만)

- [ ] **Step 1: 앱을 설치하고 기본 테마를 본다**

Run: `./gradlew :app:installDebug`

기본 테마(`nemuria_miya`)로 홈·알람·스케줄·상점 화면을 라이트/다크 양쪽에서 본다.

Expected: 변경 전과 눈에 띄는 차이가 없다. 설계상 고정 상수와 파생 규칙이 모두 기존 팔레트를 재현하도록 잡혀 있으므로, 차이가 보이면 파생 규칙이 틀린 것이다.

- [ ] **Step 2: 구 스키마 문서로 확인한다**

`primaryLight`/`primaryDark` 없이 `primary`만 있는 기존 테마 문서를 적용해 본다.

Expected: `primary` 값이 라이트·다크 양쪽 강조색으로 쓰이고, 색이 정상 적용된다.

- [ ] **Step 3: 어두운 primary로 대비를 확인한다**

관리자 웹에서 `primaryLight`를 `#800101`로 저장하고 앱에서 적용한다.

Expected: 상점의 "적용"·"무료로 받기" 버튼 글자가 흰색으로 읽힌다. 예전 코드였다면 `#F5F5F5` 바탕색이 글자로 쓰여 거의 안 보였을 자리다.

- [ ] **Step 4: 커밋할 것이 있으면 커밋한다**

이 태스크에서 발견한 문제를 고쳤다면 해당 태스크의 커밋 규칙을 따른다.

---

## 남은 일 (이 플랜 범위 밖)

- **언락 uid 캡처 버그.** `ThemeRepositoryImpl`의 `unlockedIdsShared`가 `by lazy`로 uid를 한 번만 캡처해, 로그인 시점에 따라 언락 목록이 빈 값으로 고정된다. 이 플랜이 끝난 뒤 별도로 고친다. `MiyaThemeDebug` 태그의 언락 관련 로그도 그때 함께 정리한다.
