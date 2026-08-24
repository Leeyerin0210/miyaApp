package com.nemuria.miya.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 파스텔 리디자인의 기본 카드. 흰 배경 + 큰 라운드 + 옅은 그림자.
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MiyaTheme.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        shadowElevation = 2.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * 아이콘 + 텍스트 알약 버튼 (예: "알림 켜짐"). 활성 시 primary 외곽선/텍스트.
 */
@Composable
fun SoftPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    active: Boolean = true,
) {
    val colors = MiyaTheme.colors
    val contentColor = if (active) colors.primary else colors.inkMuted
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) colors.surfaceMuted else colors.surface,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.5f)),
        modifier = modifier.clip(RoundedCornerShape(50)),
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * "✦ D-DAY" 같은 섹션 헤더.
 */
@Composable
fun SoftSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = "✦", color = colors.secondary, fontSize = 16.sp)
        Text(
            text = title,
            color = colors.primary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

/**
 * 둥근 배지 (예: LIVE).
 */
@Composable
fun SoftBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(colors.primary)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.surface,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = text,
            color = colors.surface,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

/**
 * 파스텔 리디자인 톤의 입력 필드. surfaceMuted 배경의 알약형 필드로, 포커스 시 primary 테두리만 은은하게 드러난다.
 * 기본 Material OutlinedTextField(각진 보라 포커스 링)를 대체해 로그인/이메일 인증 화면에 앱의 룩을 맞춘다.
 */
@Composable
fun MiyaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
) {
    val colors = MiyaTheme.colors
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label?.let { { Text(it) } },
        singleLine = singleLine,
        shape = RoundedCornerShape(18.dp),
        visualTransformation = if (isPassword) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceMuted,
            unfocusedContainerColor = colors.surfaceMuted,
            disabledContainerColor = colors.surfaceMuted,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            cursorColor = colors.primary,
            focusedLabelColor = colors.primary,
            unfocusedLabelColor = colors.ink.copy(alpha = 0.6f),
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
        ),
    )
}

// =================================================================
// 프리뷰
//
// 앱 전체가 쓰는 기본 부품이라, 여기서 손보면 모든 화면이 함께 바뀐다.
// =================================================================

@Preview(showBackground = true, name = "카드")
@Composable
private fun SoftCardPreview() {
    MiyaTheme {
        Column(
            modifier = Modifier
                .background(MiyaTheme.colors.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SoftCard {
                SoftSectionHeader(title = "제목이 있는 카드")
                Text("본문이 들어갑니다.", color = MiyaTheme.colors.ink)
            }
            SoftCard(onClick = {}) {
                Text("눌리는 카드", color = MiyaTheme.colors.ink)
            }
        }
    }
}

@Preview(showBackground = true, name = "알약 버튼")
@Composable
private fun SoftPillButtonPreview() {
    MiyaTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SoftPillButton(text = "켜짐", onClick = {})
            SoftPillButton(text = "꺼짐", onClick = {}, active = false)
            SoftPillButton(text = "아이콘", onClick = {}, icon = Icons.Default.Add)
        }
    }
}

@Preview(showBackground = true, name = "구역 머리글")
@Composable
private fun SoftSectionHeaderPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            SoftSectionHeader(title = "알람 음성")
        }
    }
}

@Preview(showBackground = true, name = "배지")
@Composable
private fun SoftBadgePreview() {
    MiyaTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SoftBadge(text = "6개")
            SoftBadge(text = "LIVE", icon = Icons.Default.Add)
        }
    }
}

@Preview(showBackground = true, name = "입력 칸")
@Composable
private fun MiyaTextFieldPreview() {
    MiyaTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MiyaTextField(value = "", onValueChange = {}, label = "이메일")
            MiyaTextField(value = "miya@example.com", onValueChange = {}, label = "이메일")
            MiyaTextField(
                value = "비밀번호",
                onValueChange = {},
                label = "비밀번호",
                isPassword = true,
            )
        }
    }
}
