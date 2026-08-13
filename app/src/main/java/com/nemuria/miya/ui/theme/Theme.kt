package com.nemuria.miya.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.nemuria.miya.domain.model.MiyaFontType

val LocalMiyaColors = staticCompositionLocalOf { MiyaDefaultColors }

@Composable
fun MiyaTheme(
    primaryLightHex: String = DefaultPrimaryLightHex,
    primaryDarkHex: String = DefaultPrimaryDarkHex,
    fontType: MiyaFontType = MiyaFontType.DEFAULT,
    /** 설정 화면의 다크 모드 스위치. null이면 시스템 설정을 따른다. */
    darkModeOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val isDark = darkModeOverride ?: isSystemInDarkTheme()
    val targetColors = if (isDark) {
        buildMiyaColors(primaryDarkHex.toColor(), isDark = true)
    } else {
        buildMiyaColors(primaryLightHex.toColor(), isDark = false)
    }

    // 테마 전환 시 색이 부드럽게 넘어가도록 애니메이션 적용
    val animatedColors = MiyaColors(
        background = animateColorAsState(targetColors.background, tween(600), label = "bg").value,
        surface = animateColorAsState(targetColors.surface, tween(600), label = "surface").value,
        ink = animateColorAsState(targetColors.ink, tween(600), label = "ink").value,
        surfaceMuted = animateColorAsState(targetColors.surfaceMuted, tween(600), label = "surfaceMuted").value,
        primary = animateColorAsState(targetColors.primary, tween(600), label = "primary").value,
        secondary = animateColorAsState(targetColors.secondary, tween(600), label = "secondary").value,
        inkMuted = animateColorAsState(targetColors.inkMuted, tween(600), label = "inkMuted").value,
        onPrimary = animateColorAsState(targetColors.onPrimary, tween(600), label = "onPrimary").value,
    )

    // 글꼴은 하나로 통일한다. 테마가 fontType을 실어 보내도 보지 않는다 —
    // 테마마다 글꼴이 갈리면 같은 앱인데 화면마다 인상이 달라진다.
    //
    // 되돌리려면 아래 한 줄을 fontType 분기로 바꾸면 된다. 값은 Firestore와
    // ThemeManager에 그대로 흐르고 있어서 배선을 다시 깔 필요가 없다.
    val typography = GhanaTypography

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

    CompositionLocalProvider(LocalMiyaColors provides animatedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}

object MiyaTheme {
    val colors: MiyaColors
        @Composable
        get() = LocalMiyaColors.current

    /** 앱 전역 Switch 배색. 트랙(켜짐)은 primary, 동그라미는 항상 surface로 대비를 준다. */
    val switchColors: SwitchColors
        @Composable
        get() = SwitchDefaults.colors(
            checkedThumbColor = colors.surface,
            checkedTrackColor = colors.primary,
        )
}
