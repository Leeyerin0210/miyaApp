package com.nemuria.miya.ui.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.sheetImageUrl
import com.nemuria.miya.ui.theme.LocalMiyaColors
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.buildMiyaColors
import com.nemuria.miya.ui.theme.toColor

/**
 * 테마를 꾹 눌렀을 때 뜨는 시트. 그 테마의 메인 컬러로 물들어, 연결된 보이스팩을 보여 주고
 * 바로 들어 보거나 그 목소리로 알람을 만들 수 있다. 맨 아래 버튼이 테마 적용이다.
 *
 * 잠긴 테마도 똑같이 열린다. 머리 이미지는 표지로 바뀌고, 맨 아래 버튼이 잠금 문구가 되며,
 * 잠긴 팩은 자물쇠를 달고 눌러도 펼치지 않고 잠금 시트로 이어진다.
 *
 * 높이는 팩 개수와 상관없이 화면의 절반으로 고정한다. 팩이 적으면 시트가 짧게 떴다가
 * 많으면 화면을 다 덮어 들쭉날쭉했다. 팩 목록만 안에서 스크롤하고 적용 버튼은 늘 보인다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePreviewSheet(
    theme: Theme,
    packs: List<VoicePack>,
    voicesByPack: Map<String, List<VoiceAsset>>,
    isApplied: Boolean,
    isLocked: Boolean,
    isPackLocked: (VoicePack) -> Boolean,
    expandedPackId: String?,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onApply: () -> Unit,
    onTogglePack: (VoicePack) -> Unit,
    onPlayVoice: (VoiceAsset) -> Unit,
    onCreateAlarmWithVoice: (VoiceAsset) -> Unit,
    onDismiss: () -> Unit,
    /** 적용하려고 이미지·글꼴을 받는 중. 버튼을 막고 "준비하는 중"으로 바꾼다. */
    isApplying: Boolean = false,
) {
    val base = MiyaTheme.colors
    // 앱이 쓰는 다크 모드 판정(설정 스위치 우선)을 배경색 밝기로 되짚는다.
    val isDark = base.background.luminance() < 0.5f
    // ThemeManager가 다크 모드에서 primaryDark를 입히므로 시트도 같은 색을 쓴다.
    val accent = remember(theme, isDark) { theme.primaryHexFor(isDark).toColor() }
    val tinted = remember(accent, isDark, base) {
        val built = buildMiyaColors(accent, isDark)
        base.copy(primary = built.primary, secondary = built.secondary, onPrimary = built.onPrimary)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 바탕은 테마 색을 섞지 않고 지금 앱의 배경 그대로 둔다. 바탕까지 물들이면
        // 그 테마를 적용하면 배경도 바뀌는 것처럼 읽힌다(테마가 바꾸는 건 강조색뿐이다).
        containerColor = base.background,
        contentColor = base.ink,
        scrimColor = base.ink.copy(alpha = 0.32f),
        dragHandle = null,
    ) {
        // 시트 안의 목소리 행 등이 이 테마의 색을 따르도록 primary를 바꿔 끼운다.
        CompositionLocalProvider(LocalMiyaColors provides tinted) {
            ThemePreviewSheetContent(
                theme = theme,
                accent = accent,
                packs = packs,
                voicesByPack = voicesByPack,
                isApplied = isApplied,
                isApplying = isApplying,
                isLocked = isLocked,
                isPackLocked = isPackLocked,
                expandedPackId = expandedPackId,
                playingVoiceId = playingVoiceId,
                isBuffering = isBuffering,
                isPlaying = isPlaying,
                onApply = onApply,
                onTogglePack = onTogglePack,
                onPlayVoice = onPlayVoice,
                onCreateAlarmWithVoice = onCreateAlarmWithVoice,
                modifier = Modifier.fillMaxHeight(0.5f),
            )
        }
    }
}

@Composable
private fun ThemePreviewSheetContent(
    theme: Theme,
    accent: Color,
    packs: List<VoicePack>,
    voicesByPack: Map<String, List<VoiceAsset>>,
    isApplied: Boolean,
    isApplying: Boolean,
    isLocked: Boolean,
    isPackLocked: (VoicePack) -> Boolean,
    expandedPackId: String?,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onApply: () -> Unit,
    onTogglePack: (VoicePack) -> Unit,
    onPlayVoice: (VoiceAsset) -> Unit,
    onCreateAlarmWithVoice: (VoiceAsset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Column(modifier = modifier.fillMaxWidth().navigationBarsPadding()) {
        // 머리: 표지와 이름. 절반 높이 안에 목록 자리를 남기려고 낮게 둔다.
        Box(modifier = Modifier.fillMaxWidth().height(120.dp)) {
            val imageUrl = theme.sheetImageUrl(isLocked)
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = theme.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), accent))),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
            )
            if (isLocked) {
                LockBadge(
                    minSubMonth = theme.minSubMonth,
                    modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
                )
            }
            Text(
                text = theme.name,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(accent))

        if (packs.isEmpty()) {
            EmptyVoicePacks(accent = accent, modifier = Modifier.weight(1f))
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp),
            ) {
                Text(
                    text = "보이스팩 ${packs.size}개",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                packs.forEachIndexed { index, pack ->
                    if (index > 0) {
                        HorizontalDivider(color = colors.ink.copy(alpha = 0.06f))
                    }
                    val packLocked = isPackLocked(pack)
                    VoicePackCard(
                        pack = pack,
                        voices = voicesByPack[pack.id].orEmpty(),
                        isLocked = packLocked,
                        expanded = !packLocked && expandedPackId == pack.id,
                        playingVoiceId = playingVoiceId,
                        isBuffering = isBuffering,
                        isPlaying = isPlaying,
                        onToggle = { onTogglePack(pack) },
                        onPlayVoice = onPlayVoice,
                        onCreateAlarmWithVoice = onCreateAlarmWithVoice,
                        accent = accent,
                        accentFilled = true,
                    )
                }
            }
        }

        Button(
            onClick = onApply,
            enabled = isLocked || (!isApplied && !isApplying),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = colors.onPrimary,
                disabledContainerColor = accent.copy(alpha = 0.5f),
                disabledContentColor = colors.onPrimary.copy(alpha = 0.8f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(52.dp),
        ) {
            Text(
                text = when {
                    isLocked -> lockBadgeText(theme.minSubMonth)
                    isApplied -> "적용 중"
                    isApplying -> "테마를 준비하는 중…"
                    else -> "이 테마 적용하기"
                },
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** 연결된 보이스팩이 없을 때 목록 자리에 가운데로 띄우는 빈 화면. */
@Composable
private fun EmptyVoicePacks(accent: Color, modifier: Modifier = Modifier) {
    val colors = MiyaTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.LibraryMusic,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "아직 보이스팩이 없어요",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
        )
    }
}

// =================================================================
// 프리뷰 — 시트 창은 프리뷰에 안 뜨므로 내용만 본다.
// =================================================================

private val previewPacks = listOf(
    VoicePack(id = "p1", name = "생일 보이스팩"),
    VoicePack(id = "p2", name = "아침 보이스팩"),
)

private val previewVoices = mapOf(
    "p1" to listOf(
        VoiceAsset(id = "v1", packId = "p1", name = "상냥한 아침", audioUrl = ""),
        VoiceAsset(id = "v2", packId = "p1", name = "발랄한 인사", audioUrl = ""),
    ),
    "p2" to listOf(VoiceAsset(id = "v3", packId = "p2", name = "느긋한 기상", audioUrl = "")),
)

@Composable
private fun PreviewContent(
    theme: Theme,
    isLocked: Boolean,
    isApplied: Boolean = false,
    packs: List<VoicePack> = previewPacks,
) {
    val isDark = isSystemInDarkTheme()
    val accent = theme.primaryHexFor(isDark).toColor()
    val base = MiyaTheme.colors
    val built = buildMiyaColors(accent, isDark)
    CompositionLocalProvider(
        LocalMiyaColors provides base.copy(primary = built.primary, secondary = built.secondary, onPrimary = built.onPrimary),
    ) {
        Column(modifier = Modifier.background(base.background)) {
            ThemePreviewSheetContent(
                modifier = Modifier.height(440.dp),
                theme = theme,
                accent = accent,
                packs = packs,
                voicesByPack = previewVoices,
                isApplied = isApplied,
                isApplying = false,
                isLocked = isLocked,
                isPackLocked = { it.id == "p2" && isLocked },
                expandedPackId = "p1",
                playingVoiceId = "v1",
                isBuffering = false,
                isPlaying = true,
                onApply = {},
                onTogglePack = {},
                onPlayVoice = {},
                onCreateAlarmWithVoice = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "열린 테마")
@Composable
private fun ThemePreviewSheetOpenPreview() {
    MiyaTheme { PreviewContent(Theme(id = "t1", name = "봄바람 스킨", primaryHex = "#C5A059"), isLocked = false) }
}

@Preview(showBackground = true, name = "잠긴 테마(표지 없음)")
@Composable
private fun ThemePreviewSheetLockedPreview() {
    MiyaTheme {
        PreviewContent(Theme(id = "t3", name = "새벽 스킨", primaryHex = "#6B7FD7", minSubMonth = 3), isLocked = true)
    }
}

@Preview(showBackground = true, name = "밝은 색")
@Composable
private fun ThemePreviewSheetLightAccentPreview() {
    MiyaTheme { PreviewContent(Theme(id = "t4", name = "크림 스킨", primaryHex = "#FFF5E0"), isLocked = false, isApplied = true) }
}

@Preview(showBackground = true, name = "보이스팩 없음")
@Composable
private fun ThemePreviewSheetEmptyPreview() {
    MiyaTheme { PreviewContent(Theme(id = "t5", name = "기본 테마", primaryHex = "#C5A059"), isLocked = false, packs = emptyList()) }
}
