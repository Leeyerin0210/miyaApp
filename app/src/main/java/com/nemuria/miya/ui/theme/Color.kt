package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color

// 파스텔 라벤더 기본 팔레트 (테마 미적용 시 fallback)
val LavenderBackground = Color(0xFFF7F5FB)
val LavenderSurface = Color(0xFFFFFFFF)
val LavenderInk = Color(0xFF3A3444)
val LavenderTint = Color(0xFFEFEAF8)
val LavenderDeep = Color(0xFF6B5FA8)
val LavenderPrimary = Color(0xFF8E7CC3)
val LavenderSecondary = Color(0xFFB9A8E8)
val LavenderNeutral = Color(0xFFA79FB5)

val LavenderDarkBackground = Color(0xFF17141F)
val LavenderDarkSurface = Color(0xFF221E2E)
val LavenderDarkInk = Color(0xFFEDE9F5)
val LavenderDarkTint = Color(0xFF2C2740)
val LavenderDarkDeep = Color(0xFFC5B8EE)
val LavenderDarkPrimary = Color(0xFFA995DE)
val LavenderDarkSecondary = Color(0xFF8E7CC3)
val LavenderDarkNeutral = Color(0xFF7A7390)

/**
 * Converts a hex color string (e.g., "#FFD700" or "#AAFFD700") to a Compose [Color].
 * Defaults to [Color.Gray] if the string is invalid.
 */
fun String.toColor(): Color {
    return try {
        Color(android.graphics.Color.parseColor(this))
    } catch (e: Exception) {
        Color.Gray
    }
}
