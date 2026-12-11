package com.nemuria.miya.ui.alarm

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.theme.MiyaTheme
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun AlarmItem(
    alarm: MiyaAlarm,
    packVoicesMap: Map<VoicePack, List<VoiceAsset>>,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    /** 두 칸 배치에서 오른쪽에 열려 있는 알람이면 테두리로 짚어 준다. */
    selected: Boolean = false,
) {
    val colors = MiyaTheme.colors
    val enabled = alarm.isEnabled
    val contentAlpha = if (enabled) 1f else 0.4f
    var menuExpanded by remember { mutableStateOf(false) }

    val now = remember(alarm) { LocalDateTime.now() }
    val next = remember(alarm, now) { alarm.nextTriggerDateTime(now) }

    SoftCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.border(1.5.dp, colors.primary, RoundedCornerShape(24.dp)) else Modifier,
            )
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // 편집 휠과 같은 12시간제로 보인다.
                val timeText = alarmTimeText(alarm.time)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = timeText.amPm,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink.copy(alpha = contentAlpha * 0.7f),
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = timeText.clock,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink.copy(alpha = contentAlpha),
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                if (!alarm.title.isNullOrEmpty()) {
                    Text(
                        text = alarm.title,
                        fontSize = 14.sp,
                        color = colors.ink.copy(alpha = contentAlpha),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    val voiceName = resolveVoiceName(alarm.voiceId, packVoicesMap)
                    if (voiceName != null) {
                        AlarmTag(text = "미야 - $voiceName", alpha = contentAlpha)
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onToggle() },
                        colors = MiyaTheme.switchColors,
                    )
                    Column {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "더보기",
                                tint = colors.inkMuted,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("삭제") },
                                leadingIcon = {
                                    Icon(Icons.Default.Delete, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
                Text(
                    text = formatCountdown(next, now),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary.copy(alpha = contentAlpha),
                )
                Text(
                    text = dayLabel(next.toLocalDate(), now.toLocalDate()),
                    fontSize = 12.sp,
                    color = colors.inkMuted.copy(alpha = contentAlpha),
                )
            }
        }
    }
}

@Composable
private fun AlarmTag(text: String, alpha: Float) {
    val colors = MiyaTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.surfaceMuted.copy(alpha = alpha),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            color = colors.primary.copy(alpha = alpha),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun resolveVoiceName(voiceId: String, packVoicesMap: Map<VoicePack, List<VoiceAsset>>): String? {
    if (voiceId == "default_voice") return "기본 목소리"
    return packVoicesMap.values.flatten().firstOrNull { it.id == voiceId }?.name
}

/** 알람이 다음번에 실제로 울릴 시각. */
private fun MiyaAlarm.nextTriggerDateTime(now: LocalDateTime): LocalDateTime {
    return when {
        date != null -> LocalDateTime.of(date, time)
        repeatDays.isNotEmpty() -> {
            (0..7)
                .map { offset -> now.toLocalDate().plusDays(offset.toLong()) }
                .first { candidate ->
                    candidate.dayOfWeek in repeatDays && LocalDateTime.of(candidate, time).isAfter(now)
                }
                .let { LocalDateTime.of(it, time) }
        }

        else -> {
            val todayTrigger = LocalDateTime.of(now.toLocalDate(), time)
            if (todayTrigger.isAfter(now)) todayTrigger else todayTrigger.plusDays(1)
        }
    }
}

private fun formatCountdown(target: LocalDateTime, now: LocalDateTime): String {
    val totalMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(0)
    val days = totalMinutes / (24 * 60)
    if (days > 0) return "${days}일 후"
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) "${hours}시간 ${mins}분 후" else "${mins}분 후"
}

private fun dayLabel(target: LocalDate, today: LocalDate): String = when (target) {
    today -> "오늘"
    today.plusDays(1) -> "내일"
    else -> target.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)
}

// =================================================================
// 프리뷰
// =================================================================

private val previewItemTheme = VoicePack(id = "t1", name = "기본 보이스팩")

private val previewItemVoices = mapOf(
    previewItemTheme to listOf(
        VoiceAsset(id = "v1", packId = "t1", name = "상냥한 아침", audioUrl = ""),
    ),
)

@Preview(showBackground = true, name = "알람 한 줄 — 반복")
@Composable
private fun AlarmItemRepeatPreview() {
    MiyaTheme {
        AlarmItem(
            alarm = MiyaAlarm(
                id = 1,
                time = LocalTime.of(7, 30),
                voiceId = "v1",
                title = "출근",
                repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                isEnabled = true,
            ),
            packVoicesMap = previewItemVoices,
            onToggle = {},
            onDelete = {},
            onClick = {},
        )
    }
}

@Preview(showBackground = true, name = "알람 한 줄 — 꺼짐")
@Composable
private fun AlarmItemDisabledPreview() {
    MiyaTheme {
        AlarmItem(
            alarm = MiyaAlarm(
                id = 2,
                time = LocalTime.of(6, 0),
                voiceId = "default_voice",
                title = null,
                repeatDays = emptySet(),
                isEnabled = false,
            ),
            packVoicesMap = previewItemVoices,
            onToggle = {},
            onDelete = {},
            onClick = {},
        )
    }
}

@Preview(showBackground = true, name = "태그")
@Composable
private fun AlarmTagPreview() {
    MiyaTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlarmTag(text = "미야 - 기본 목소리", alpha = 1f)
            AlarmTag(text = "꺼짐", alpha = 0.4f)
        }
    }
}
