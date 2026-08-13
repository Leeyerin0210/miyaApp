package com.nemuria.miya.ui.shop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind
import com.nemuria.miya.domain.model.ThemeUnlockMethod
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.toColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopScreen(
    viewModel: ShopViewModel = hiltViewModel(),
    /** 목소리 행의 알람 버튼 — 그 목소리가 지정된 새 알람 편집 화면으로 넘긴다. */
    onCreateAlarmWithVoice: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = MiyaTheme.colors

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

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
            MiyaTopBar(title = "테마") {
                // IconButton이 아니라 맨 아이콘을 쓴다. IconButton은 48dp 터치
                // 영역을 잡아서 상단바 높이를 혼자 키우고, 그만큼 아래 칩과의
                // 간격이 벌어졌다. 알람 화면의 설정 아이콘과 같은 방식이다.
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "코드 입력",
                    tint = colors.primary,
                    modifier = Modifier
                        .size(26.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { viewModel.openCodeDialog() },
                        ),
                )
            }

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
                        columns = GridCells.Fixed(3), // 옵션 이미지처럼 썸네일을 작고 많이 보여주게 3열
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.filteredThemes) { theme ->
                            ShopThemeCard(theme = theme, onClick = { viewModel.selectTheme(theme) })
                        }
                        item { Spacer(modifier = Modifier.height(100.dp)) }
                        item { Spacer(modifier = Modifier.height(100.dp)) }
                        item { Spacer(modifier = Modifier.height(100.dp)) }
                    }
                }

                GalleryFilter.VOICE_PACK -> {
                    if (uiState.filteredThemes.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (uiState.searchQuery.isBlank()) {
                                    "아직 받을 수 있는 보이스팩이 없어요"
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
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(uiState.filteredThemes) { pack ->
                                val voices = uiState.voicesByPack[pack.id].orEmpty()
                                // 대표 목소리를 지정하는 필드가 없어서 목록의 첫 항목으로
                                // 갈음한다. voices 질의에 orderBy가 없어 순서는 문서 id 순이다.
                                val first = voices.firstOrNull()
                                val isThisRow = first != null && uiState.currentlyPlayingAssetId == first.id
                                VoicePackRow(
                                    pack = pack,
                                    voiceCount = voices.size,
                                    isBuffering = isThisRow && uiState.isBuffering,
                                    isPlaying = isThisRow && uiState.isPlaying,
                                    onClick = { viewModel.selectTheme(pack) },
                                    onUnlock = { viewModel.unlockTheme(pack.id) },
                                    onPlay = first?.let { voice ->
                                        { viewModel.playVoice(voice.id, voice.audioUrl) }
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

        // Modal Bottom Sheet for Details
        if (uiState.selectedTheme != null) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.selectTheme(null) },
                sheetState = sheetState,
                containerColor = colors.surface,
                dragHandle = { BottomSheetDefaults.DragHandle() },
            ) {
                ThemeDetailSheetContent(
                    theme = uiState.selectedTheme!!,
                    voiceAssets = uiState.themeVoices,
                    playingAssetId = uiState.currentlyPlayingAssetId,
                    isBuffering = uiState.isBuffering,
                    isPlaying = uiState.isPlaying,
                    appliedThemeId = uiState.appliedThemeId,
                    unlockError = uiState.unlockError,
                    onUnlock = { viewModel.unlockTheme(it) },
                    onApply = { viewModel.applyTheme(it) },
                    onPlayVoice = { id, url -> viewModel.playVoice(id, url) },
                    onCreateAlarmWithVoice = { voiceId ->
                        viewModel.stopVoice()
                        viewModel.selectTheme(null)
                        onCreateAlarmWithVoice(voiceId)
                    },
                )
            }
        }

        if (uiState.showCodeDialog) {
            CodeRedeemDialog(
                codeInput = uiState.codeInput,
                error = uiState.codeError,
                redeeming = uiState.codeRedeeming,
                successThemeName = uiState.codeSuccessThemeName,
                onInputChange = viewModel::onCodeInputChange,
                onSubmit = viewModel::submitCode,
                onDismiss = viewModel::closeCodeDialog,
            )
        }
    }
}

@Composable
fun ShopThemeCard(
    theme: Theme,
    onClick: () -> Unit
) {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceMuted)
            .clickable { onClick() }
    ) {
        if (theme.imageUrl != null) {
            AsyncImage(
                model = theme.imageUrl,
                contentDescription = theme.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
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
 * 보이스팩 한 줄.
 *
 * 팩은 표지가 없을 때가 많고 "적용"도 없다. 그리드 카드로 그리면 누르면 적용되는
 * 물건처럼 보이는데다 정작 판단 기준인 목소리 개수가 들어갈 자리가 없다. 그래서
 * 세로 목록 행으로 따로 그린다.
 *
 * [onPlay]가 null이면 재생할 목소리가 없다는 뜻이라 ▶를 그리지 않는다.
 */
@Composable
fun VoicePackRow(
    pack: Theme,
    voiceCount: Int,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onUnlock: () -> Unit,
    onPlay: (() -> Unit)?,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceMuted)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(pack.primaryHex.toColor().copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            if (pack.imageUrl != null) {
                AsyncImage(
                    model = pack.imageUrl,
                    contentDescription = pack.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = pack.primaryHex.toColor(),
                    modifier = Modifier.size(26.dp),
                )
            }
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
                text = if (voiceCount == 0) "목소리 준비 중" else "목소리 ${voiceCount}개",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // 오른쪽 버튼은 행과 별개의 클릭 대상이다. 자체 clickable이 행의 클릭을
        // 삼켜서, 버튼을 눌렀을 때 상세 시트가 같이 열리지 않는다.
        when {
            !pack.isUnlocked -> {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable { onUnlock() },
                ) {
                    Text(
                        text = "받기",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            onPlay != null -> {
                // 상세 시트의 VoiceAssetRow와 같은 시각 언어를 쓴다.
                Surface(
                    shape = CircleShape,
                    color = colors.secondary.copy(alpha = 0.15f),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onPlay() },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                color = colors.secondary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else if (isPlaying) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .background(colors.secondary, RoundedCornerShape(2.dp))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "미리듣기",
                                tint = colors.secondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            // 개방했는데 재생할 목소리가 없으면 오른쪽을 비운다.
        }
    }
}

@Composable
fun ThemeDetailSheetContent(
    theme: Theme,
    voiceAssets: List<VoiceAsset>,
    playingAssetId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    appliedThemeId: String,
    unlockError: String?,
    onUnlock: (String) -> Unit,
    onApply: (String) -> Unit,
    onPlayVoice: (String, String) -> Unit,
    onCreateAlarmWithVoice: (String) -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Avatar
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(
                    if (theme.imageUrl != null) Color.Gray
                    else theme.primaryHex.toColor().copy(alpha = 0.25f)
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (theme.imageUrl != null) {
                AsyncImage(
                    model = theme.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else if (theme.kind == ThemeKind.VOICE_PACK) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = theme.primaryHex.toColor(),
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Name
        Text(
            text = theme.name,
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            fontWeight = FontWeight.Bold
        )

        if (theme.kind == ThemeKind.VOICE_PACK) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "목소리 ${voiceAssets.size}개",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 개방/적용 버튼
        val isApplied = appliedThemeId == theme.id
        when {
            !theme.isUnlocked -> {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.width(160.dp).height(40.dp).clickable { onUnlock(theme.id) },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("무료로 받기", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // 보이스팩은 외형이 없어 적용할 대상이 아니다. 버튼 자리를 비우고
            // 아래 목소리 목록이 주역이 되게 한다.
            !theme.isApplicable -> {
                Text(
                    text = "개방 완료 · 알람에서 선택할 수 있습니다",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                )
            }
            isApplied -> {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.width(160.dp).height(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("적용 중", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.width(160.dp).height(40.dp).clickable { onApply(theme.id) },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("적용", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 개방 실패는 반드시 눈에 보여야 한다 — 예전엔 조용히 삼켜서
        // 버튼을 눌러도 아무 일도 일어나지 않는 것처럼 보였다.
        if (unlockError != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = unlockError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(40.dp))

        // Voice Assets Header
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                text = "Voice Assets",
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(voiceAssets) { asset ->
                val isThisAssetBuffering = isBuffering && playingAssetId == asset.id
                val isThisAssetPlaying = isPlaying && playingAssetId == asset.id

                VoiceAssetRow(
                    asset = asset,
                    isBuffering = isThisAssetBuffering,
                    isPlaying = isThisAssetPlaying,
                    // 개방 전에는 알람에 쓸 수 없으니 버튼을 내보내지 않는다.
                    canCreateAlarm = theme.isUnlocked,
                    onPlayClick = { onPlayVoice(asset.id, asset.audioUrl) },
                    onCreateAlarmClick = { onCreateAlarmWithVoice(asset.id) },
                )
            }
        }
    }
}

@Composable
fun VoiceAssetRow(
    asset: VoiceAsset,
    isBuffering: Boolean,
    isPlaying: Boolean,
    canCreateAlarm: Boolean,
    onPlayClick: () -> Unit,
    onCreateAlarmClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Play Circle
        Surface(
            shape = CircleShape,
            color = colors.secondary.copy(alpha = 0.15f),
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable { onPlayClick() }
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = colors.secondary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                } else if (isPlaying) {
                    Box(modifier = Modifier
                        .size(16.dp)
                        .background(colors.secondary, RoundedCornerShape(2.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = colors.secondary,
                        modifier = Modifier.size(24.dp) // adjusted for scale
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Text info
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = asset.name,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.ink,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Preview",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink.copy(alpha = 0.6f)
            )
        }

        // 미리듣고 마음에 든 그 목소리로 바로 알람을 만든다.
        if (canCreateAlarm) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                modifier = Modifier.clickable { onCreateAlarmClick() },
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
}

// =================================================================
// 프리뷰 — 화면 자체는 hiltViewModel을 받아 조각만 본다.
// =================================================================

private val previewShopTheme = Theme(
    id = "t1",
    name = "봄바람 스킨",
    primaryHex = "#C5A059",
    isUnlocked = true,
)

private val previewLockedPack = Theme(
    id = "t2",
    name = "잠긴 보이스팩",
    unlockMethod = ThemeUnlockMethod.CODE,
    kind = ThemeKind.VOICE_PACK,
)

private val previewShopVoices = listOf(
    VoiceAsset(id = "v1", themeId = "t1", name = "상냥한 아침", audioUrl = ""),
    VoiceAsset(id = "v2", themeId = "t1", name = "발랄한 인사", audioUrl = ""),
)

@Preview(showBackground = true, name = "테마 카드")
@Composable
private fun ShopThemeCardPreview() {
    MiyaTheme {
        Row {
            ShopThemeCard(theme = previewShopTheme, onClick = {})
            ShopThemeCard(theme = previewLockedPack, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "보이스팩 한 줄")
@Composable
private fun VoicePackRowPreview() {
    MiyaTheme {
        Column {
            VoicePackRow(
                pack = previewShopTheme,
                voiceCount = 4,
                isBuffering = false,
                isPlaying = false,
                onClick = {},
                onUnlock = {},
                onPlay = {},
            )
            VoicePackRow(
                pack = previewLockedPack,
                voiceCount = 2,
                isBuffering = false,
                isPlaying = false,
                onClick = {},
                onUnlock = {},
                onPlay = null,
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
                canCreateAlarm = true,
                onPlayClick = {},
                onCreateAlarmClick = {},
            )
            VoiceAssetRow(
                asset = previewShopVoices[1],
                isBuffering = true,
                isPlaying = false,
                canCreateAlarm = false,
                onPlayClick = {},
                onCreateAlarmClick = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "테마 상세", heightDp = 640)
@Composable
private fun ThemeDetailSheetContentPreview() {
    MiyaTheme {
        ThemeDetailSheetContent(
            theme = previewShopTheme,
            voiceAssets = previewShopVoices,
            playingAssetId = null,
            isBuffering = false,
            isPlaying = false,
            appliedThemeId = "t0",
            unlockError = null,
            onUnlock = {},
            onApply = {},
            onPlayVoice = { _, _ -> },
            onCreateAlarmWithVoice = {},
        )
    }
}
