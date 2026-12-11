package com.nemuria.miya.ui.shop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.galleryImageUrl
import com.nemuria.miya.ui.openChzzkChannel
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.buildMiyaColors
import com.nemuria.miya.ui.theme.toColor

@OptIn(ExperimentalMaterial3Api::class)
/**
 * 테마 썸네일 열 수.
 *
 * 폰에서는 썸네일을 작고 많이 보여 주려고 3열이다. 그대로 두면 펼친 폴더블에서
 * 한 장이 250dp를 넘게 커져 한 화면에 여섯 장밖에 안 보인다. 폭이 600dp를
 * 넘으면 한 장이 대략 150dp가 되도록 열을 늘린다(갤럭시 폴드 4열, 픽셀 폴드 5열).
 * 높이는 보지 않는다. 폰을 가로로 눕혀도 썸네일이 커지는 건 같아서다.
 */
internal fun themeGridColumns(widthDp: Int): Int =
    if (widthDp < 600) 3 else ((widthDp - 40) / 150).coerceIn(4, 6)

@Composable
fun ShopScreen(
    viewModel: ShopViewModel = hiltViewModel(),
    /** 목소리 행의 알람 버튼 — 그 목소리가 지정된 새 알람 편집 화면으로 넘긴다. */
    onCreateAlarmWithVoice: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = MiyaTheme.colors
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.message.collect { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() }
    }

    uiState.lockedItem?.let { item ->
        LockedThemeSheet(
            item = item,
            state = SubscriberLock.lockState(item.minSubMonth, uiState.entitlement),
            loginAvailable = viewModel.loginAvailable,
            refreshing = uiState.refreshing,
            message = uiState.refreshMessage,
            onLogin = { viewModel.startLogin(context) },
            onOpenChannel = { context.openChzzkChannel() },
            onRefresh = viewModel::refreshLock,
            onDismiss = viewModel::dismissLocked,
        )
    }

    uiState.previewTheme()?.let { theme ->
        ThemePreviewSheet(
            theme = theme,
            packs = uiState.previewPacks(),
            voicesByPack = uiState.voicesByPack,
            isApplied = theme.id == uiState.appliedThemeId,
            isApplying = theme.id == uiState.applyingThemeId,
            isLocked = uiState.isLocked(theme.minSubMonth),
            isPackLocked = { pack -> uiState.isLocked(pack.minSubMonth) },
            expandedPackId = uiState.expandedPackId,
            playingVoiceId = uiState.currentlyPlayingAssetId,
            isBuffering = uiState.isBuffering,
            isPlaying = uiState.isPlaying,
            onApply = { viewModel.applyTheme(theme) },
            onTogglePack = viewModel::togglePack,
            onPlayVoice = { voice -> viewModel.playVoice(voice.id, voice.audioUrl) },
            onCreateAlarmWithVoice = { voice ->
                // 돌아왔을 때 시트가 다시 열려 있지 않도록 닫고(재생도 멈춘다) 넘어간다.
                viewModel.closePreview()
                onCreateAlarmWithVoice(voice.id)
            },
            onDismiss = viewModel::closePreview,
        )
    }

    Scaffold(
        containerColor = colors.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                // 다른 화면과 같은 20dp. 예전에는 이 화면만 16dp라 제목 시작
                // 위치가 어긋나 보였다.
                .padding(horizontal = 20.dp)
        ) {
            MiyaTopBar(title = "테마")

            Spacer(modifier = Modifier.height(TopBarGap))

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("테마 이름으로 검색...", color = colors.primary.copy(alpha = 0.5f))
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.primary) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.primary.copy(alpha = 0.3f),
                    focusedTextColor = colors.primary,
                    unfocusedTextColor = colors.primary,
                    cursorColor = colors.primary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "테마를 꾹 누르면 보이스팩을 볼 수 있어요",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )

            Spacer(modifier = Modifier.height(16.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(themeGridColumns(LocalConfiguration.current.screenWidthDp)),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.filteredThemes) { theme ->
                    // 짧게 누르면 바로 적용하고, 꾹 누르면 그 테마의 보이스팩 시트를 연다.
                    // 잠긴 테마를 짧게 누르면 적용하지 않고 잠금 시트를 띄운다.
                    ShopThemeCard(
                        theme = theme,
                        isApplied = theme.id == uiState.appliedThemeId,
                        isApplying = theme.id == uiState.applyingThemeId,
                        isLocked = uiState.isLocked(theme.minSubMonth),
                        onClick = { viewModel.applyTheme(theme) },
                        onLongClick = { viewModel.openPreview(theme) },
                    )
                }
                // 바텀 탭이 마지막 줄을 가리지 않게 띄운다. 열 수가 바뀌어도
                // 한 줄을 통째로 쓰도록 폭 전체에 걸친다.
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(modifier = Modifier.height(100.dp))
                }
            }
        }

    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShopThemeCard(
    theme: Theme,
    onClick: () -> Unit,
    /** 꾹 누르면. 갤러리에서는 보이스팩 미리보기 시트를 연다. */
    onLongClick: () -> Unit = {},
    isApplied: Boolean = false,
    /** 적용하려고 이미지·글꼴을 받는 중이면 카드 가운데에 로딩을 돌린다. */
    isApplying: Boolean = false,
    /** 구독 개월수가 모자라 잠겼으면 자물쇠와 "구독 N개월부터"를 단다. */
    isLocked: Boolean = false,
) {
    val colors = MiyaTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .clip(shape)
            .background(colors.surfaceMuted)
            // 적용 중인 테마는 테두리로 표시한다. 시트가 없어졌으니 지금 무엇이
            // 적용돼 있는지 알려 줄 곳이 카드밖에 없다.
            .then(
                if (isApplied) {
                    Modifier.border(3.dp, colors.primary, shape)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
    ) {
        // 잠긴 테마의 메인 이미지는 서버가 막으므로, 공개 표지가 있으면 그것을 쓴다.
        val imageUrl = theme.galleryImageUrl()
        if (imageUrl != null) {
            // 표지를 받아 오는 데 시간이 걸린다. 그동안 빈 회색 칸만 두면 고장처럼
            // 보이므로, 카드마다 다 받을 때까지 가운데에 로딩을 돌린다.
            var isImageLoading by remember(imageUrl) { mutableStateOf(true) }
            AsyncImage(
                model = imageUrl,
                contentDescription = theme.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onLoading = { isImageLoading = true },
                onSuccess = { isImageLoading = false },
                onError = { isImageLoading = false },
            )
            if (isImageLoading || isApplying) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp),
                )
            }
        } else {
            // 표지가 없을 수 있다. 빈 칸으로 두면 그리드가 깨져 보이므로
            // 그 테마의 강조색으로 카드를 직접 그린다.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                theme.primaryHex.toColor().copy(alpha = 0.45f),
                                colors.surfaceMuted,
                            ),
                        )
                    ),
            )
        }

        // 텍스트 가독성을 위한 하단 블랙 그라데이션 오버레이
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)),
                        startY = 150f
                    )
                )
        )

        if (isApplied) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "적용 중",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        if (isLocked) {
            LockBadge(
                minSubMonth = theme.minSubMonth,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }

        // 테마 이름
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Text(
                text = theme.name,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 보이스팩 한 장. 누르면 아래로 목소리 목록이 펼쳐지고, 목소리마다 따로 들어 볼 수 있다.
 *
 * 테마 미리보기 시트 안에 놓이므로 카드·그림자 없이 납작한 행으로 그린다. 시트가 이미
 * 한 장의 판이라, 그 안에 그림자 카드를 또 겹치면 무겁고 복잡해 보였다.
 * 팩 사이 구분선은 시트가 긋는다.
 *
 * 색은 모두 적용 중인 테마의 primary에서 나온다. 팩마다 다른 강조색을 쓰면
 * 테마를 바꿨을 때 이 화면만 따로 논다.
 */
@Composable
fun VoicePackCard(
    pack: VoicePack,
    voices: List<VoiceAsset>,
    expanded: Boolean,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    onPlayVoice: (VoiceAsset) -> Unit,
    onCreateAlarmWithVoice: (VoiceAsset) -> Unit,
    /** 잠긴 팩은 펼치지 않고, 누르면 [onToggle]이 잠금 시트를 띄운다. */
    isLocked: Boolean = false,
    /** 아이콘·강조 글자 색. 기본은 적용 테마의 primary이고, 테마 미리보기 시트는 그 테마의 색을 넘긴다. */
    accent: Color = MiyaTheme.colors.primary,
    /** true면 아이콘 상자를 [accent]로 꽉 채우고 아이콘을 onAccent 색으로 그린다. */
    accentFilled: Boolean = false,
) {
    val colors = MiyaTheme.colors
    val onAccent = remember(accent, colors.background) { buildMiyaColors(accent, isDark = colors.background.luminance() < 0.5f).onPrimary }
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "packArrow")

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = isLocked || voices.isNotEmpty()) { onToggle() }
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (accentFilled) accent else accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (accentFilled) onAccent else accent,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pack.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    // 아직 목소리가 안 올라온 팩을 "목소리 0개"라고 쓰면 고장처럼 읽힌다.
                    text = when {
                        isLocked -> lockBadgeText(pack.minSubMonth)
                        voices.isEmpty() -> "목소리 준비 중"
                        else -> "목소리 ${voices.size}개"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLocked) accent else colors.inkMuted,
                )
            }

            if (isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "잠김",
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            } else if (voices.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "접기" else "펼치기",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(24.dp).rotate(arrowRotation),
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 목소리 행을 팩 이름 시작선(아이콘 40 + 간격 14 + 행 여백 4)에 맞춰 들인다.
                Column(
                    modifier = Modifier.padding(start = 58.dp, end = 4.dp, bottom = 8.dp),
                ) {
                    voices.forEach { voice ->
                        val isThis = playingVoiceId == voice.id
                        VoiceAssetRow(
                            asset = voice,
                            isBuffering = isThis && isBuffering,
                            isPlaying = isThis && isPlaying,
                            onPlayClick = { onPlayVoice(voice) },
                            onCreateAlarmClick = { onCreateAlarmWithVoice(voice) },
                        )
                    }
                }
            }
        }
    }
}

/** 잠긴 테마 카드 모서리의 자물쇠와 "구독 N개월부터". */
@Composable
internal fun LockBadge(minSubMonth: Int, modifier: Modifier = Modifier) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surface.copy(alpha = 0.92f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(12.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = lockBadgeText(minSubMonth),
            style = MaterialTheme.typography.labelSmall,
            color = colors.ink,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** 펼친 보이스팩 안의 목소리 한 줄. 재생 버튼, 이름, 이 목소리로 알람 만들기. */
@Composable
fun VoiceAssetRow(
    asset: VoiceAsset,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onPlayClick: () -> Unit,
    onCreateAlarmClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val active = isPlaying || isBuffering
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (active) colors.primary else colors.primary.copy(alpha = 0.12f))
                .clickable { onPlayClick() },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isBuffering -> CircularProgressIndicator(
                    color = colors.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                isPlaying -> Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(colors.onPrimary, RoundedCornerShape(2.dp)),
                )
                else -> Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "미리듣기",
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = asset.name,
            style = MaterialTheme.typography.bodyMedium,
            color = if (active) colors.primary else colors.ink,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.width(8.dp))

        // 미리듣고 마음에 든 그 목소리로 바로 알람을 만든다.
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onCreateAlarmClick() },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AddAlarm,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "알람",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// =================================================================
// 프리뷰 — 화면 자체는 hiltViewModel을 받아 조각만 본다.
// =================================================================

private val previewShopTheme = Theme(
    id = "t1",
    name = "봄바람 스킨",
    primaryHex = "#C5A059",
)

private val previewShopTheme2 = Theme(
    id = "t3",
    name = "새벽 스킨",
    primaryHex = "#6B7FD7",
    minSubMonth = 3,
)

private val previewVoicePack = VoicePack(
    id = "t2",
    name = "생일 보이스팩",
)

private val previewShopVoices = listOf(
    VoiceAsset(id = "v1", packId = "t2", name = "상냥한 아침", audioUrl = ""),
    VoiceAsset(id = "v2", packId = "t2", name = "발랄한 인사", audioUrl = ""),
)

@Preview(showBackground = true, name = "테마 카드")
@Composable
private fun ShopThemeCardPreview() {
    MiyaTheme {
        Row {
            ShopThemeCard(theme = previewShopTheme, onClick = {}, isApplied = true)
            ShopThemeCard(theme = previewShopTheme2, onClick = {}, isLocked = true)
        }
    }
}

@Preview(showBackground = true, name = "보이스팩 카드")
@Composable
private fun VoicePackCardPreview() {
    MiyaTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VoicePackCard(
                pack = previewVoicePack,
                voices = previewShopVoices,
                expanded = true,
                playingVoiceId = "v1",
                isBuffering = false,
                isPlaying = true,
                onToggle = {},
                onPlayVoice = {},
                onCreateAlarmWithVoice = {},
            )
            VoicePackCard(
                pack = previewVoicePack,
                voices = previewShopVoices,
                expanded = false,
                playingVoiceId = null,
                isBuffering = false,
                isPlaying = false,
                onToggle = {},
                onPlayVoice = {},
                onCreateAlarmWithVoice = {},
            )
            VoicePackCard(
                pack = previewVoicePack.copy(minSubMonth = 3),
                voices = previewShopVoices,
                expanded = false,
                playingVoiceId = null,
                isBuffering = false,
                isPlaying = false,
                onToggle = {},
                onPlayVoice = {},
                onCreateAlarmWithVoice = {},
                isLocked = true,
            )
        }
    }
}

@Preview(showBackground = true, name = "목소리 한 줄")
@Composable
private fun VoiceAssetRowPreview() {
    MiyaTheme {
        Column {
            VoiceAssetRow(
                asset = previewShopVoices[0],
                isBuffering = false,
                isPlaying = true,
                onPlayClick = {},
                onCreateAlarmClick = {},
            )
            VoiceAssetRow(
                asset = previewShopVoices[1],
                isBuffering = true,
                isPlaying = false,
                onPlayClick = {},
                onCreateAlarmClick = {},
            )
        }
    }
}
