package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nemuria.miya.BuildConfig
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun InfoSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpen: (SettingsRoute) -> Unit,
) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    var notReady by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "정보", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(title = "버전", value = BuildConfig.VERSION_NAME)

        SettingsRow(
            title = "개인정보처리방침",
            showArrow = true,
            onClick = { if (!context.openLink(SettingsLinks.PRIVACY_POLICY)) notReady = true },
        )

        SettingsRow(
            title = "이용약관",
            showArrow = true,
            onClick = { if (!context.openLink(SettingsLinks.TERMS)) notReady = true },
        )

        SettingsRow(
            title = "오픈소스 라이선스",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.License) },
        )

        SettingsRow(
            title = "문의하기",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Contact) },
        )

        SettingsRow(
            title = "Analytics 동의",
            value = if (settings.analyticsEnabled) "동의함" else "동의 안 함",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Analytics) },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (notReady) {
        NotReadyDialog(onDismiss = { notReady = false })
    }
}

@Composable
fun AnalyticsConsentScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    var notReady by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        MiyaTopBar(title = "Analytics 동의", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsSwitchRow(
            title = "Analytics 사용",
            description = "앱 개선을 위해 익명 데이터를 수집하는 것에 동의합니다.",
            checked = settings.analyticsEnabled,
            onCheckedChange = { viewModel.setAnalyticsEnabled(it) },
        )

        SettingsRow(
            title = "자세히 알아보기",
            titleColor = colors.primary,
            onClick = { if (!context.openLink(SettingsLinks.ANALYTICS_INFO)) notReady = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (notReady) {
        NotReadyDialog(onDismiss = { notReady = false })
    }
}

/** 주소가 아직 없을 때. 아무 일도 일어나지 않는 것처럼 보이지 않게 알린다. */
@Composable
fun NotReadyDialog(onDismiss: () -> Unit) {
    val colors = MiyaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        text = { Text("아직 준비 중이에요. 조금만 기다려 주세요.", color = colors.ink) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("확인", color = colors.primary) }
        },
    )
}

// =================================================================
// 프리뷰 — 화면 자체는 ViewModel을 받아 조각만 본다.
// =================================================================

@Preview(showBackground = true, name = "준비 중 안내")
@Composable
private fun NotReadyDialogPreview() {
    MiyaTheme { NotReadyDialog(onDismiss = {}) }
}
