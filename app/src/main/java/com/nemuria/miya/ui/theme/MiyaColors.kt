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
