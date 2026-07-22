package com.nemuria.miya.ui.shop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.theme.MiyaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopScreen(
    viewModel: ShopViewModel = hiltViewModel()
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
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Voice Shop",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { viewModel.openCodeDialog() }) {
                    Icon(Icons.Default.Add, contentDescription = "코드 입력", tint = colors.primary)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "새로운 테마와 목소리를 찾아보세요.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.primary.copy(alpha = 0.7f)
            )

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("테마 이름으로 검색...", color = colors.primary.copy(alpha = 0.5f)) },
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
                    onPlayVoice = { id, url -> viewModel.playVoice(id, url) }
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
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Voices",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f)
            )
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
    onPlayVoice: (String, String) -> Unit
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
                .background(Color.Gray)
        ) {
            if (theme.imageUrl != null) {
                AsyncImage(
                    model = theme.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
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
                    onPlayClick = { onPlayVoice(asset.id, asset.audioUrl) }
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
    onPlayClick: () -> Unit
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
    }
}
