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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.BuildConfig
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun InfoSettingsScreen(
    onBack: (() -> Unit)?,
    onOpen: (SettingsRoute) -> Unit,
) {
    val colors = MiyaTheme.colors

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
            title = "이용약관",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Terms) },
        )

        SettingsRow(
            title = "개인정보 처리방침",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Privacy) },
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

        Spacer(Modifier.height(120.dp))
    }
}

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
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "정보")
@Composable
private fun InfoSettingsScreenPreview() {
    MiyaTheme { InfoSettingsScreen(onBack = {}, onOpen = {}) }
}

@Preview(showBackground = true, name = "준비 중 안내")
@Composable
private fun NotReadyDialogPreview() {
    MiyaTheme { NotReadyDialog(onDismiss = {}) }
}
