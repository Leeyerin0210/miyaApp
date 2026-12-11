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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme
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

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GalleryFilter.entries.forEach { filter ->
                    val selected = uiState.filter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.onFilterChange(filter) },
                        label = { Text(filter.label) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Transparent,
                            labelColor = colors.primary.copy(alpha = 0.7f),
                            selectedContainerColor = colors.primary,
                            selectedLabelColor = colors.onPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.primary.copy(alpha = 0.3f),
                            selectedBorderColor = colors.primary,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    // 지금 보고 있는 종류를 자리표시자가 그대로 말해준다.
                    val hint = when (uiState.filter) {
                        GalleryFilter.SKIN -> "테마 이름으로 검색..."
                        GalleryFilter.VOICE_PACK -> "보이스팩 이름으로 검색..."
                    }
                    Text(hint, color = colors.primary.copy(alpha = 0.5f))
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

            Spacer(modifier = Modifier.height(24.dp))

            // 스킨은 표지를 보고 고르고, 보이스팩은 목소리 개수를 보고 고른다.
            // 판단 기준이 달라서 본문 자체를 다르게 그린다.
            when (uiState.filter) {
                GalleryFilter.SKIN -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(themeGridColumns(LocalConfiguration.current.screenWidthDp)),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.filteredThemes) { theme ->
                            // 누르면 바로 적용한다. 예전에는 상세 시트를 띄우고 그 안의
                            // "적용"을 한 번 더 눌러야 했는데, 스킨 시트에는 고를 것이
                            // 적용 버튼 하나뿐이라 한 단계를 헛돌게 했다.
                            // 잠긴 테마를 누르면 적용하지 않고 잠금 시트를 띄운다.
                            ShopThemeCard(
                                theme = theme,
                                isApplied = theme.id == uiState.appliedThemeId,
                                isLocked = uiState.isLocked(theme.minSubMonth),
                                onClick = { viewModel.applyTheme(theme) },
                            )
                        }
                        // 바텀 탭이 마지막 줄을 가리지 않게 띄운다. 열 수가 바뀌어도
                        // 한 줄을 통째로 쓰도록 폭 전체에 걸친다.
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(modifier = Modifier.height(100.dp))
                        }
                    }
                }

                GalleryFilter.VOICE_PACK -> {
                    if (uiState.filteredPacks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (uiState.searchQuery.isBlank()) {
                                    "아직 보이스팩이 없어요"
                                } else {
                                    "\"${uiState.searchQuery.trim()}\"와 맞는 보이스팩이 없어요"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            // 카드 그림자가 아래로 번질 자리를 남긴다.
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(uiState.filteredPacks, key = { it.id }) { pack ->
                                val locked = uiState.isLocked(pack.minSubMonth)
                                VoicePackCard(
                                    pack = pack,
                                    voices = uiState.voicesByPack[pack.id].orEmpty(),
                                    isLocked = locked,
                                    expanded = !locked && uiState.expandedPackId == pack.id,
                                    playingVoiceId = uiState.currentlyPlayingAssetId,
                                    isBuffering = uiState.isBuffering,
                                    isPlaying = uiState.isPlaying,
                                    onToggle = { viewModel.togglePack(pack) },
                                    onPlayVoice = { voice -> viewModel.playVoice(voice.id, voice.audioUrl) },
                                    onCreateAlarmWithVoice = { voice ->
                                        viewModel.stopVoice()
                                        onCreateAlarmWithVoice(voice.id)
                                    },
                                )
                            }
                            // 바텀 탭이 마지막 행을 가리지 않게 띄운다.
                            item { Spacer(modifier = Modifier.height(100.dp)) }
                        }
                    }
                }
            }
        }

    }
}

@Composable
fun ShopThemeCard(
    theme: Theme,
    onClick: () -> Unit,
    isApplied: Boolean = false,
    /** 구독 개월수가 모자라 잠겼으면 자물쇠와 "구독 N개월부터"를 단다. */
    isLocked: Boolean = false,
) {
    val colors = MiyaTheme.colors
    val shape = RoundedCornerShape(20.dp)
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
            .clickable { onClick() }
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
            if (isImageLoading) {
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
 * 홈 화면과 같은 흰 카드와 그림자([SoftCard])를 쓴다. 예전에는 회색 판에 팩의
 * "첫 목소리"만 재생하는 버튼을 달았고, 나머지 목소리는 아래에서 올라오는 시트를
 * 열어야 볼 수 있었다.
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
) {
    val colors = MiyaTheme.colors
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "packArrow")

    SoftCard(contentPadding = 0.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isLocked || voices.isNotEmpty()) { onToggle() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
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
                    color = if (isLocked) colors.primary else colors.inkMuted,
                )
            }

            if (isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "잠김",
                    tint = colors.primary,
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
                HorizontalDivider(
                    color = colors.ink.copy(alpha = 0.06f),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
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
private fun LockBadge(minSubMonth: Int, modifier: Modifier = Modifier) {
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
