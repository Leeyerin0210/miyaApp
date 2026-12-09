package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Switch
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.GuerrillaMode
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun BroadcastSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenDnd: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val broadcast by viewModel.broadcast.collectAsState()
    val voices by viewModel.voices.collectAsState()
    val subscriptionPending by viewModel.subscriptionPending.collectAsState()
    var editingVoice by remember { mutableStateOf(false) }
    var editingGuerrilla by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "방송 알림", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(
            title = "알림 켬/끔",
            description = "방송이 실제로 켜지면 울려요",
            onClick = { viewModel.setBroadcastEnabled(!broadcast.enabled) },
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (subscriptionPending) {
                        Text("연결 대기 중", color = colors.inkMuted, style = MaterialTheme.typography.labelMedium)
                    }
                    Switch(
                        checked = broadcast.enabled,
                        onCheckedChange = { viewModel.setBroadcastEnabled(it) },
                        colors = MiyaTheme.switchColors,
                    )
                }
            },
        )

        SettingsRow(
            title = "편성표에 없는 방송",
            description = "편성표에 없이 갑자기 켜진 방송을 어떻게 알릴지 정합니다.",
            value = guerrillaLabel(broadcast.guerrillaMode),
            showArrow = true,
            onClick = { editingGuerrilla = true },
        )

        SettingsRow(
            title = "알림 목소리",
            description = "방송 알림에 사용할 목소리를 선택합니다.",
            value = voices.find { it.id == broadcast.voiceId }?.name ?: "선택 안 함",
            showArrow = true,
            onClick = { editingVoice = true },
        )

        SettingsRow(
            title = "방해금지 시간",
            description = "방송 알림을 받지 않을 시간을 설정합니다.",
            showArrow = true,
            onClick = onOpenDnd,
        )

        Spacer(Modifier.height(120.dp))
    }

    if (editingGuerrilla) {
        SettingsChoiceDialog(
            title = "편성표에 없는 방송",
            options = GuerrillaMode.entries,
            selected = broadcast.guerrillaMode,
            label = ::guerrillaLabel,
            onSelect = { viewModel.setGuerrillaMode(it) },
            onDismiss = { editingGuerrilla = false },
        )
    }

    if (editingVoice) {
        val options = listOf("") + voices.map { it.id }
        SettingsChoiceDialog(
            title = "알림 목소리",
            options = options,
            selected = broadcast.voiceId,
            label = { id -> if (id.isBlank()) "선택 안 함" else voices.find { it.id == id }?.name ?: id },
            onSelect = { viewModel.setBroadcastVoice(it) },
            onDismiss = { editingVoice = false },
        )
    }
}

private fun guerrillaLabel(mode: GuerrillaMode): String = when (mode) {
    GuerrillaMode.FULLSCREEN -> "풀스크린으로 울리기"
    GuerrillaMode.NOTIFICATION -> "알림만 받기"
    GuerrillaMode.OFF -> "받지 않기"
}

private val DayLabels = listOf("월", "화", "수", "목", "금", "토", "일")

/**
 * 방해금지 시간.
 *
 * 저장소는 요일마다 창을 하나씩 들고 있지만, 유저가 요일마다 다른 시간을 쓰는 경우는
 * 드물다. 화면은 시간대 하나로 보여주고, 어느 요일에 적용할지만 칩으로 고르게 한다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DndSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val windows by viewModel.dndWindows.collectAsState()

    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    val anyEnabled = windows.any { it.enabled }
    // 시간은 모든 요일이 같은 값을 쓴다. 표시값은 첫 창에서 가져온다.
    val startMinute = windows.firstOrNull()?.startMinute ?: 22 * 60
    val endMinute = windows.firstOrNull()?.endMinute ?: 7 * 60

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "방해금지 시간", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsSwitchRow(
            title = "방해금지 시간 사용",
            checked = anyEnabled,
            onCheckedChange = { viewModel.setDndEnabled(it) },
        )

        SettingsRow(
            title = "시작 시간",
            value = formatMinute(startMinute),
            onClick = { editingStart = true },
        )

        SettingsRow(
            title = "종료 시간",
            value = formatMinute(endMinute),
            onClick = { editingEnd = true },
        )

        SettingsRow(
            title = "반복",
            value = repeatSummary(windows),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 저장소는 1=월 .. 7=일이고, 칩은 일요일부터 보여준다.
            val order = listOf(7, 1, 2, 3, 4, 5, 6)
            order.forEach { day ->
                val on = windows.find { it.dayOfWeek == day }?.enabled == true
                DayChip(
                    label = DayLabels[day - 1],
                    selected = on,
                    onClick = { viewModel.toggleDndDay(day) },
                )
            }
        }

        Spacer(Modifier.height(120.dp))
    }

    if (editingStart) {
        TimeDialog(
            title = "시작 시간",
            initialMinute = startMinute,
            onConfirm = { viewModel.setDndTime(it, endMinute) },
            onDismiss = { editingStart = false },
        )
    }

    if (editingEnd) {
        TimeDialog(
            title = "종료 시간",
            initialMinute = endMinute,
            onConfirm = { viewModel.setDndTime(startMinute, it) },
            onDismiss = { editingEnd = false },
        )
    }
}

@Composable
private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MiyaTheme.colors
    Surface(
        shape = CircleShape,
        color = if (selected) colors.primary else colors.surfaceMuted,
        onClick = onClick,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = label,
                color = if (selected) colors.onPrimary else colors.inkMuted,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    title: String,
    initialMinute: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(title, color = colors.ink, fontWeight = FontWeight.Bold) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(state.hour * 60 + state.minute)
                onDismiss()
            }) { Text("확인", color = colors.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", color = colors.inkMuted) }
        },
    )
}

/** "오후 10:00" 형태. 시스템 로케일과 무관하게 화면 안에서 표기를 통일한다. */
private fun formatMinute(minute: Int): String {
    val hour24 = minute / 60
    val min = minute % 60
    val ampm = if (hour24 < 12) "오전" else "오후"
    val hour12 = when {
        hour24 % 12 == 0 -> 12
        else -> hour24 % 12
    }
    return "%s %d:%02d".format(ampm, hour12, min)
}

private fun repeatSummary(windows: List<DndWindow>): String {
    val enabled = windows.filter { it.enabled }.map { it.dayOfWeek }.toSet()
    return when {
        enabled.isEmpty() -> "안 함"
        enabled.size == 7 -> "매일"
        enabled == setOf(1, 2, 3, 4, 5) -> "주중"
        enabled == setOf(6, 7) -> "주말"
        else -> enabled.sorted().joinToString(", ") { DayLabels[it - 1] }
    }
}

// =================================================================
// 프리뷰 — 화면 자체는 ViewModel을 받아 조각만 본다.
// =================================================================

@Preview(showBackground = true, name = "요일 칩")
@Composable
private fun DayChipPreview() {
    MiyaTheme {
        Row {
            DayChip(label = "월", selected = true, onClick = {})
            DayChip(label = "화", selected = false, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "시각 대화상자")
@Composable
private fun TimeDialogPreview() {
    MiyaTheme {
        TimeDialog(title = "시작 시각", initialMinute = 23 * 60, onConfirm = {}, onDismiss = {})
    }
}

@Preview(showBackground = true, name = "편성표에 없는 방송 대화상자")
@Composable
private fun GuerrillaDialogPreview() {
    MiyaTheme {
        SettingsChoiceDialog(
            title = "편성표에 없는 방송",
            options = GuerrillaMode.entries,
            selected = GuerrillaMode.NOTIFICATION,
            label = ::guerrillaLabel,
            onSelect = {},
            onDismiss = {},
        )
    }
}
