package com.nemuria.miya.ui.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.lerp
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
 * 잠긴 테마는 서버가 메인 이미지를 막으므로 표지(흐린 것)만 보이고, 팩도 같은 잠금 규칙을 따른다.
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
) {
    val base = MiyaTheme.colors
    val accent = remember(theme.primaryHex) { theme.primaryHex.toColor() }
    // 앱이 쓰는 다크 모드 판정(설정 스위치 우선)을 배경색 밝기로 되짚는다.
    val isDark = base.background.luminance() < 0.5f
    val tinted = remember(accent, isDark, base) {
        val built = buildMiyaColors(accent, isDark)
        base.copy(primary = built.primary, secondary = built.secondary, onPrimary = built.onPrimary)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lerp(base.surface, accent, 0.08f),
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
) {
    val colors = MiyaTheme.colors
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        // 머리: 표지와 이름
        Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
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

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 잠긴 테마는 표지만 보여 주고 보이스팩 목록은 두지 않는다.
            if (!isLocked) {
                Text(
                    text = "보이스팩 ${packs.size}개",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                )
                if (packs.isEmpty()) {
                    Text(
                        text = "아직 보이스팩이 없어요",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                    )
                } else {
                    packs.forEach { pack ->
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
        }

        Button(
            onClick = onApply,
            enabled = !isApplied,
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
                    else -> "이 테마 적용하기"
                },
                fontWeight = FontWeight.Bold,
            )
        }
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
private fun PreviewContent(theme: Theme, isLocked: Boolean, isApplied: Boolean = false) {
    val accent = theme.primaryHex.toColor()
    val isDark = isSystemInDarkTheme()
    val base = MiyaTheme.colors
    val built = buildMiyaColors(accent, isDark)
    CompositionLocalProvider(
        LocalMiyaColors provides base.copy(primary = built.primary, secondary = built.secondary, onPrimary = built.onPrimary),
    ) {
        Column(modifier = Modifier.background(lerp(base.surface, accent, 0.08f))) {
            ThemePreviewSheetContent(
                theme = theme,
                accent = accent,
                packs = if (isLocked) emptyList() else previewPacks,
                voicesByPack = previewVoices,
                isApplied = isApplied,
                isLocked = isLocked,
                isPackLocked = { false },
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
