package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 목소리 캐시가 얼마나 쌓였는지 보여주고 비운다.
 *
 * 기준 용량 200MB는 기기 저장소 한도가 아니라 "이 정도면 정리할 때"라는 눈금이다.
 * 넘어도 앱이 막지는 않는다.
 */
private const val VoiceQuotaBytes = 200L * 1024 * 1024

@Composable
fun StorageSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val storedBytes by viewModel.storedVoiceBytes.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    // 다른 화면에서 목소리를 받고 돌아왔을 수 있다.
    LaunchedEffect(Unit) { viewModel.refreshStorage() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        MiyaTopBar(title = "저장 공간", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = "목소리 용량",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.ink,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${formatBytes(storedBytes)} / ${formatBytes(VoiceQuotaBytes)} 사용 중",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (storedBytes.toFloat() / VoiceQuotaBytes).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = colors.primary,
                trackColor = colors.primary.copy(alpha = 0.15f),
            )
        }

        SettingsRow(
            title = "저장된 목소리",
            value = formatBytes(storedBytes),
        )

        SettingsRow(
            title = "목소리 삭제",
            description = "저장된 목소리를 삭제하여 용량을 확보합니다.",
            showArrow = true,
            onClick = { confirmClear = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = colors.surface,
            title = { Text("저장된 목소리를 지울까요?", color = colors.ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "알람이 울릴 때 다시 받습니다. 그때 인터넷이 없으면 기본 알람음이 나옵니다.",
                    color = colors.inkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    viewModel.clearStoredVoices()
                }) { Text("삭제", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("취소", color = colors.inkMuted) }
            },
        )
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / 1024.0 / 1024.0
    return when {
        mb >= 1024 -> "%.1fGB".format(mb / 1024)
        mb >= 1 -> "%.1fMB".format(mb)
        bytes > 0 -> "%.0fKB".format(bytes / 1024.0)
        else -> "0MB"
    }
}
