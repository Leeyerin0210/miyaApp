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
