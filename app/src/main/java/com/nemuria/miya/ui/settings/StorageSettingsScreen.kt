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
import com.nemuria.miya.domain.model.VideoLimitMbOptions
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 받아 둔 목소리·영상이 얼마나 쌓였는지 보여주고 정리한다.
 *
 * 목소리 기준 용량 200MB는 기기 저장소 한도가 아니라 "이 정도면 정리할 때"라는
 * 눈금이다. 넘어도 앱이 막지는 않는다.
 *
 * 영상은 다르다. 한 편이 최대 20MB라 눈금만으로는 계속 쌓이므로, 유저가 정한
 * 한도를 넘으면 앱이 오래 안 쓴 것부터 지운다. 알람이 쓰는 영상은 빼고 고른다 —
 * 목소리와 달리 영상은 알람이 울릴 때 다시 받지 않기 때문이다.
 */
private const val VoiceQuotaBytes = 200L * 1024 * 1024

@Composable
fun StorageSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: (() -> Unit)?,
) {
    val colors = MiyaTheme.colors
    val storedBytes by viewModel.storedVoiceBytes.collectAsState()
    val storedVideoBytes by viewModel.storedVideoBytes.collectAsState()
    val settings by viewModel.settings.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClearVideos by remember { mutableStateOf(false) }
    var editingVideoLimit by remember { mutableStateOf(false) }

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

        SettingsRow(
            title = "저장된 영상",
            value = formatBytes(storedVideoBytes),
        )

        SettingsRow(
            title = "영상 보관 한도",
            description = "한도를 넘으면 오래 쓰지 않은 영상부터 지웁니다. 알람이 쓰는 영상은 지우지 않습니다.",
            value = settings.videoLimitSummary,
            showArrow = true,
            onClick = { editingVideoLimit = true },
        )

        SettingsRow(
            title = "영상 삭제",
            description = "알람이 쓰지 않는 영상을 지웁니다.",
            showArrow = true,
            onClick = { confirmClearVideos = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (editingVideoLimit) {
        SettingsChoiceDialog(
            title = "영상 보관 한도",
            options = VideoLimitMbOptions,
            selected = settings.videoLimitMb,
            label = { if (it <= 0) "제한 없음" else "${it}MB" },
            onSelect = { viewModel.setVideoLimit(it) },
            onDismiss = { editingVideoLimit = false },
        )
    }

    if (confirmClearVideos) {
        AlertDialog(
            onDismissRequest = { confirmClearVideos = false },
            containerColor = colors.surface,
            title = { Text("저장된 영상을 지울까요?", color = colors.ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "알람에 걸린 영상은 남깁니다. 나머지는 다시 고를 때 받습니다.",
                    color = colors.inkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearVideos = false
                    viewModel.deleteUnusedVideos()
                }) { Text("삭제", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearVideos = false }) { Text("취소", color = colors.inkMuted) }
            },
        )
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
