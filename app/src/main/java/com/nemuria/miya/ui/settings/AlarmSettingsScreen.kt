package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nemuria.miya.domain.model.AutoStopMinuteOptions
import com.nemuria.miya.domain.model.SnoozeCountOptions
import com.nemuria.miya.domain.model.SnoozeMinuteOptions
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun AlarmSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val settings by viewModel.settings.collectAsState()
    val voices by viewModel.voices.collectAsState()

    var editingSnooze by remember { mutableStateOf(false) }
    var editingAutoStop by remember { mutableStateOf(false) }
    var editingVoice by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "알람 설정", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(
            title = "스누즈",
            description = "스누즈 간격 및 반복 횟수를 설정합니다.",
            value = settings.snoozeSummary,
            showArrow = true,
            onClick = { editingSnooze = true },
        )

        VolumeRow(
            volume = settings.alarmVolume,
            onVolumeChange = { viewModel.setAlarmVolume(it) },
        )

        SettingsSwitchRow(
            title = "진동",
            description = "알람 시 진동 사용 여부를 설정합니다.",
            checked = settings.vibrate,
            onCheckedChange = { viewModel.setVibrate(it) },
        )

        SettingsRow(
            title = "자동 종료",
            description = "알람이 자동으로 종료되는 시간을 설정합니다.",
            value = settings.autoStopSummary,
            showArrow = true,
            onClick = { editingAutoStop = true },
        )

        SettingsRow(
            title = "기본 목소리",
            description = "알람 기본 목소리를 선택합니다.",
            value = voices.find { it.id == settings.defaultVoiceId }?.name ?: "선택 안 함",
            showArrow = true,
            onClick = { editingVoice = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (editingSnooze) {
        SnoozeDialog(
            minutes = settings.snoozeMinutes,
            count = settings.snoozeCount,
            onApply = { m, c -> viewModel.setSnooze(m, c) },
            onDismiss = { editingSnooze = false },
        )
    }

    if (editingAutoStop) {
        SettingsChoiceDialog(
            title = "자동 종료",
            options = AutoStopMinuteOptions,
            selected = settings.autoStopMinutes,
            label = { if (it <= 0) "사용 안 함" else "${it}분" },
            onSelect = { viewModel.setAutoStop(it) },
            onDismiss = { editingAutoStop = false },
        )
    }

    if (editingVoice) {
        // 목소리를 아직 하나도 받지 못한 상태에서도 "선택 안 함"은 고를 수 있어야 한다.
        val options = listOf("") + voices.map { it.id }
        SettingsChoiceDialog(
            title = "기본 목소리",
            options = options,
            selected = settings.defaultVoiceId,
            label = { id -> if (id.isBlank()) "선택 안 함" else voices.find { it.id == id }?.name ?: id },
            onSelect = { viewModel.setDefaultVoice(it) },
            onDismiss = { editingVoice = false },
        )
    }
}

/**
 * 볼륨 슬라이더.
 *
 * 놓는 순간에만 저장한다. 끄는 동안 계속 쓰면 DB에 수십 번 쓰게 된다.
 */
@Composable
private fun VolumeRow(volume: Int, onVolumeChange: (Int) -> Unit) {
    val colors = MiyaTheme.colors
    var dragging by remember { mutableStateOf(false) }
    var draft by remember(volume) { mutableFloatStateOf(volume.toFloat()) }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(
            text = "볼륨",
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            color = colors.ink,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "알람 볼륨을 설정합니다.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
        )
        Slider(
            value = if (dragging) draft else volume.toFloat(),
            onValueChange = {
                dragging = true
                draft = it
            },
            onValueChangeFinished = {
                dragging = false
                onVolumeChange(draft.toInt())
            },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.primary.copy(alpha = 0.2f),
            ),
        )
    }
}

@Composable
private fun SnoozeDialog(
    minutes: Int,
    count: Int,
    onApply: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    var pendingMinutes by remember { mutableStateOf(minutes) }
    var pendingCount by remember { mutableStateOf(count) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("스누즈", color = colors.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("간격", color = colors.primary, fontWeight = FontWeight.Bold)
                ChoiceChips(
                    options = SnoozeMinuteOptions,
                    selected = pendingMinutes,
                    label = { if (it <= 0) "사용 안 함" else "${it}분" },
                    onSelect = { pendingMinutes = it },
                )
                Spacer(Modifier.height(16.dp))
                Text("반복 횟수", color = colors.primary, fontWeight = FontWeight.Bold)
                ChoiceChips(
                    options = SnoozeCountOptions,
                    selected = pendingCount,
                    label = { "${it}회" },
                    // 스누즈를 쓰지 않기로 했으면 횟수는 의미가 없다.
                    enabled = pendingMinutes > 0,
                    onSelect = { pendingCount = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(pendingMinutes, pendingCount)
                onDismiss()
            }) { Text("적용", color = colors.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", color = colors.inkMuted) }
        },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    val colors = MiyaTheme.colors
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            androidx.compose.material3.FilterChip(
                selected = isSelected,
                enabled = enabled,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.primary,
                    selectedLabelColor = colors.onPrimary,
                    labelColor = colors.ink,
                ),
            )
        }
    }
}

// =================================================================
// 프리뷰 — 화면 자체는 ViewModel을 받아 조각만 본다.
// =================================================================

@Preview(showBackground = true, name = "볼륨 줄")
@Composable
private fun VolumeRowPreview() {
    MiyaTheme { VolumeRow(volume = 70, onVolumeChange = {}) }
}

@Preview(showBackground = true, name = "스누즈 대화상자")
@Composable
private fun SnoozeDialogPreview() {
    MiyaTheme { SnoozeDialog(minutes = 5, count = 3, onApply = { _, _ -> }, onDismiss = {}) }
}

@Preview(showBackground = true, name = "선택 칩")
@Composable
private fun ChoiceChipsPreview() {
    MiyaTheme {
        Column {
            ChoiceChips(options = listOf(1, 3, 5, 10), selected = 5, label = { "${'$'}{it}분" }, onSelect = {})
            ChoiceChips(options = listOf(1, 3, 5), selected = 3, label = { "${'$'}{it}회" }, onSelect = {}, enabled = false)
        }
    }
}
