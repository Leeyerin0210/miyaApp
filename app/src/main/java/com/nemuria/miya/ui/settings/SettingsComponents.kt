package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.shop.lockBadgeText
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 설정 목록의 기본 한 줄.
 *
 * 제목만 있는 줄, 설명이 붙은 줄, 오른쪽에 현재 값이 붙은 줄, 화살표가 붙은 줄이
 * 전부 같은 높이와 여백을 갖도록 여기 한 곳에서 만든다.
 *
 * [trailing]을 직접 넘기면 스위치나 슬라이더 같은 것을 오른쪽에 놓을 수 있고,
 * 그 경우 [value]와 [showArrow]는 쓰지 않는다.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    showArrow: Boolean = false,
    titleColor: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor ?: colors.ink,
                fontWeight = FontWeight.SemiBold,
            )
            if (description != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }

        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        } else {
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkMuted,
                )
            }
            if (showArrow) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 스위치가 오른쪽에 붙는 줄. 줄 전체를 눌러도 값이 바뀐다. */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    SettingsRow(
        title = title,
        description = description,
        modifier = modifier,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = MiyaTheme.switchColors,
            )
        },
    )
}

/** 묶음 제목. 목록이 길어져도 어디까지가 한 덩어리인지 보이게 한다. */
@Composable
fun SettingsSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MiyaTheme.colors.primary,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
    )
}

/** 값 하나를 목록에서 고르는 다이얼로그. 스누즈·자동 종료·목소리 선택이 함께 쓴다. */
@Composable
fun <T> SettingsChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    /** 고를 수 없는 항목은 흐리게 두고 눌러도 반응하지 않는다. */
    enabled: (T) -> Boolean = { true },
    /** 이름 아래 자물쇠와 함께 붙는 짧은 문구(예: "구독 3개월부터"). 없으면 null. */
    lockBadge: (T) -> String? = { null },
) {
    val colors = MiyaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(title, color = colors.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { option ->
                    val optionEnabled = enabled(option)
                    val badge = lockBadge(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = optionEnabled) {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(
                            selected = option == selected,
                            enabled = optionEnabled,
                            onClick = {
                                onSelect(option)
                                onDismiss()
                            },
                        )
                        Column {
                            Text(label(option), color = if (optionEnabled) colors.ink else colors.inkMuted)
                            if (badge != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "잠김",
                                        tint = colors.primary,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(badge, color = colors.primary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기", color = colors.primary) }
        },
    )
}

/**
 * 목소리 하나를 고르는 다이얼로그. 기본 목소리와 방송 알림 목소리가 함께 쓴다.
 *
 * 잠긴 보이스팩의 목소리는 자물쇠와 "구독 N개월부터"를 달고 새로 고를 수 없다. 지금 설정된
 * 목소리([selected])는 잠겨도 남는다. 잠긴 팩을 아직 모르면([lockedPacks]가 null) 새로 고르는 것을
 * 모두 막는다 — 판정은 알람 편집과 같은 [SubscriberLock.canPick].
 */
@Composable
fun VoiceChoiceDialog(
    title: String,
    voices: List<VoiceAsset>,
    lockedPacks: Map<String, Int>?,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 목소리를 아직 하나도 받지 못한 상태에서도 "선택 안 함"은 고를 수 있어야 한다.
    val options = listOf("") + voices.map { it.id }
    val byId = voices.associateBy { it.id }
    SettingsChoiceDialog(
        title = title,
        options = options,
        selected = selected,
        label = { id -> if (id.isBlank()) "선택 안 함" else byId[id]?.name ?: id },
        onSelect = onSelect,
        onDismiss = onDismiss,
        enabled = { id ->
            val voice = byId[id]
            voice == null || SubscriberLock.canPick(voice.packId, id == selected, lockedPacks)
        },
        lockBadge = { id -> byId[id]?.let { lockedPacks?.get(it.packId) }?.let(::lockBadgeText) },
    )
}

// =================================================================
// 프리뷰
//
// 설정 화면들은 대부분 ViewModel을 받아 프리뷰할 수 없다. 대신 그 화면들이
// 조립해 쓰는 이 부품들을 여기서 본다.
// =================================================================

@Preview(showBackground = true, name = "설정 줄 — 변형")
@Composable
private fun SettingsRowPreview() {
    MiyaTheme {
        Column(modifier = Modifier.background(MiyaTheme.colors.surface)) {
            SettingsRow(title = "제목만")
            SettingsRow(title = "값이 붙는 줄", value = "5분")
            SettingsRow(title = "설명이 붙는 줄", description = "아래에 한 줄 더 들어갑니다")
            SettingsRow(
                title = "눌러서 들어가는 줄",
                icon = Icons.Default.Notifications,
                showArrow = true,
                onClick = {},
            )
            SettingsRow(
                title = "위험한 동작",
                titleColor = MaterialTheme.colorScheme.error,
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "스위치 줄")
@Composable
private fun SettingsSwitchRowPreview() {
    MiyaTheme {
        Column(modifier = Modifier.background(MiyaTheme.colors.surface)) {
            SettingsSwitchRow(title = "켜짐", checked = true, onCheckedChange = {})
            SettingsSwitchRow(
                title = "꺼짐",
                checked = false,
                onCheckedChange = {},
                description = "설명이 함께 있는 경우",
            )
        }
    }
}

@Preview(showBackground = true, name = "구역 머리글")
@Composable
private fun SettingsSectionHeaderPreview() {
    MiyaTheme {
        Column(modifier = Modifier.background(MiyaTheme.colors.background)) {
            SettingsSectionHeader(title = "알람")
        }
    }
}

@Preview(showBackground = true, name = "선택 대화상자")
@Composable
private fun SettingsChoiceDialogPreview() {
    MiyaTheme {
        SettingsChoiceDialog(
            title = "자동 종료",
            options = listOf(1, 3, 5, 10),
            selected = 5,
            label = { "${it}분" },
            onSelect = {},
            onDismiss = {},
        )
    }
}
