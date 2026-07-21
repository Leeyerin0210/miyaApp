package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color

// 그레이 + 연갈색 기본 팔레트 (테마 미적용 시 fallback)
val LavenderBackground = Color(0xFFF5F5F5)
val LavenderSurface = Color(0xFFFFFFFF)
val LavenderInk = Color(0xFF3A3632)
val LavenderTint = Color(0xFFEDEBE8)
val LavenderDeep = Color(0xFF6B5A3F)
val LavenderPrimary = Color(0xFFC5A059) // 연갈색 (이전 테마 메인 컬러)
val LavenderSecondary = Color(0xFFD9BE84)
val LavenderNeutral = Color(0xFF9C9892)

val LavenderDarkBackground = Color(0xFF1A1A1A)
val LavenderDarkSurface = Color(0xFF242424)
val LavenderDarkInk = Color(0xFFEDEBE8)
val LavenderDarkTint = Color(0xFF2E2C29)
val LavenderDarkDeep = Color(0xFFD9C9A8)
val LavenderDarkPrimary = Color(0xFFD9B978) // 연갈색의 다크 모드용 밝은 톤
val LavenderDarkSecondary = Color(0xFFC9A66B)
val LavenderDarkNeutral = Color(0xFF8A8680)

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
