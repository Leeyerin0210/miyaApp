package com.nemuria.miya.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.VideoAlarmLimits
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.shop.lockBadgeText
import com.nemuria.miya.ui.theme.MiyaTheme

/** 목소리 알람과 영상 알람 사이의 전환 토글. 한 알람은 둘 중 하나만 갖는다. */
@Composable
fun AlarmSoundModeToggle(
    isVideo: Boolean,
    onSelectVoice: () -> Unit,
    onSelectVideo: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceMuted)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ModeTab("목소리", selected = !isVideo, modifier = Modifier.weight(1f), onClick = onSelectVoice)
        ModeTab("영상", selected = isVideo, modifier = Modifier.weight(1f), onClick = onSelectVideo)
    }
}

@Composable
private fun ModeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) colors.primary else colors.surfaceMuted)
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onPrimary else colors.inkMuted,
        )
    }
}

/**
 * 개방된 테마의 알람 영상 목록.
 *
 * 영상을 고르면 즉시 받아서 암호화해 둔다. 알람이 울리는 순간에 받으면
 * 네트워크 상태에 따라 알람이 실패하기 때문이다. 준비가 끝나야 저장할 수 있다.
 */
@Composable
fun AlarmVideoSection(
    packVideosMap: Map<VoicePack, List<VideoAsset>>,
    selectedVideoId: String?,
    preparingVideoId: String?,
    errorMessage: String?,
    onVideoSelected: (VideoAsset) -> Unit,
    /** 지금 잠긴 보이스팩(팩 id → 구독 개월수). null이면 아직 몰라서 새로 고르지 못한다. */
    lockedPacks: Map<String, Int>? = emptyMap(),
    /** 저장된 알람이 쓰던 영상. 잠긴 팩이어도 이것은 다시 고를 수 있다. */
    originalVideoId: String? = null,
) {
    val colors = MiyaTheme.colors

    SoftCard {
        Text(text = "알람 영상", fontWeight = FontWeight.Bold, color = colors.primary)

        if (packVideosMap.isEmpty()) {
            Text(
                text = "아직 사용할 수 있는 영상이 없습니다.\n테마를 개방하면 영상이 채워집니다.",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.inkMuted,
            )
            return@SoftCard
        }

        Text(
            text = "알람이 울리면 전체화면으로 재생됩니다 (최대 ${VideoAlarmLimits.MAX_DURATION_SEC}초)",
            fontSize = 12.sp,
            color = colors.inkMuted,
        )

        packVideosMap.forEach { (pack, videos) ->
            val locked = lockedPacks?.containsKey(pack.id) == true
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 6.dp),
            ) {
                Text(
                    text = if (locked) "${pack.name} · ${lockBadgeText(pack.minSubMonth)}" else pack.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (locked) colors.primary else colors.inkMuted,
                )
                if (locked) {
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "잠김",
                        tint = colors.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            videos.forEach { video ->
                val selected = video.id == selectedVideoId
                VideoRow(
                    video = video,
                    selected = selected,
                    preparing = video.id == preparingVideoId,
                    // 잠긴 팩의 영상은 새로 받지 못한다(서버가 막는다). 원래 쓰던 것만 다시 고를 수 있다.
                    enabled = SubscriberLock.canPick(video.packId, video.id == originalVideoId, lockedPacks),
                    onClick = { onVideoSelected(video) },
                )
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun VideoRow(
    video: VideoAsset,
    selected: Boolean,
    preparing: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.12f) else colors.surfaceMuted)
            .clickable(enabled = enabled && !preparing) { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.name.ifBlank { "이름 없는 영상" },
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = when {
                    selected -> colors.primary
                    enabled -> colors.ink
                    else -> colors.inkMuted
                },
            )
            Text(
                text = buildString {
                    append("${video.durationSec}초")
                    if (video.isDownloaded) append(" · 준비됨")
                },
                fontSize = 12.sp,
                color = colors.inkMuted,
            )
        }
        Spacer(modifier = Modifier.size(8.dp))
        when {
            preparing -> CircularProgressIndicator(
                color = colors.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            selected -> Text(
                text = "선택됨",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
    }
}

// =================================================================
// 프리뷰
// =================================================================

private val previewTheme = VoicePack(id = "t1", name = "기본 보이스팩")

private val previewVideos = listOf(
    VideoAsset(id = "v1", packId = "t1", name = "아침 인사", videoUrl = "", durationSec = 12),
    VideoAsset(
        id = "v2",
        packId = "t1",
        name = "저녁 인사",
        videoUrl = "",
        durationSec = 30,
        isDownloaded = true,
    ),
    VideoAsset(id = "v3", packId = "t1", name = "", videoUrl = "", durationSec = 8),
)

@Preview(showBackground = true, name = "모드 토글 — 목소리")
@Composable
private fun AlarmSoundModeTogglePreview() {
    MiyaTheme {
        AlarmSoundModeToggle(isVideo = false, onSelectVoice = {}, onSelectVideo = {})
    }
}

@Preview(showBackground = true, name = "모드 토글 — 영상")
@Composable
private fun AlarmSoundModeToggleVideoPreview() {
    MiyaTheme {
        AlarmSoundModeToggle(isVideo = true, onSelectVoice = {}, onSelectVideo = {})
    }
}

@Preview(showBackground = true, name = "모드 탭")
@Composable
private fun ModeTabPreview() {
    MiyaTheme {
        Row {
            ModeTab("선택됨", selected = true, onClick = {})
            ModeTab("선택 안 됨", selected = false, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "영상 목록", heightDp = 420)
@Composable
private fun AlarmVideoSectionPreview() {
    MiyaTheme {
        AlarmVideoSection(
            packVideosMap = mapOf(previewTheme to previewVideos),
            selectedVideoId = "v2",
            preparingVideoId = "v1",
            errorMessage = null,
            onVideoSelected = {},
        )
    }
}

@Preview(showBackground = true, name = "영상 목록 — 비어 있음")
@Composable
private fun AlarmVideoSectionEmptyPreview() {
    MiyaTheme {
        AlarmVideoSection(
            packVideosMap = emptyMap(),
            selectedVideoId = null,
            preparingVideoId = null,
            errorMessage = null,
            onVideoSelected = {},
        )
    }
}

@Preview(showBackground = true, name = "영상 목록 — 오류")
@Composable
private fun AlarmVideoSectionErrorPreview() {
    MiyaTheme {
        AlarmVideoSection(
            packVideosMap = mapOf(previewTheme to previewVideos.take(1)),
            selectedVideoId = null,
            preparingVideoId = null,
            errorMessage = "영상을 준비하지 못했습니다.",
            onVideoSelected = {},
        )
    }
}

@Preview(showBackground = true, name = "영상 한 줄")
@Composable
private fun VideoRowPreview() {
    MiyaTheme {
        Column {
            VideoRow(previewVideos[0], selected = false, preparing = false, onClick = {})
            VideoRow(previewVideos[1], selected = true, preparing = false, onClick = {})
            VideoRow(previewVideos[2], selected = false, preparing = true, onClick = {})
        }
    }
}
