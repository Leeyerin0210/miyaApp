package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.toColor

@Composable
fun DisplaySettingsScreen(
    viewModel: SettingsViewModel,
    onBack: (() -> Unit)?,
    onNavigateToThemes: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val settings by viewModel.settings.collectAsState()
    val appliedTheme by viewModel.appliedTheme.collectAsState()

    // 아직 유저가 스위치를 건드리지 않았으면 지금 시스템 값을 그대로 비춰준다.
    val systemDark = isSystemInDarkTheme()
    val darkModeOn = settings.darkMode ?: systemDark

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        MiyaTopBar(title = "화면", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsSwitchRow(
            title = "다크 모드",
            description = "다크 모드를 설정합니다.",
            checked = darkModeOn,
            onCheckedChange = { viewModel.setDarkMode(it) },
        )

        SettingsRow(
            title = "테마",
            description = "적용 중인 테마 보러가기",
            showArrow = true,
            onClick = onNavigateToThemes,
        )

        Text(
            text = "적용 중인 테마",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
        )

        Surface(
            color = colors.surfaceMuted,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clickable { onNavigateToThemes() },
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val theme = appliedTheme
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            (theme?.primaryHex ?: "#C5A059").toColor().copy(alpha = 0.25f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (theme?.imageUrl != null) {
                        AsyncImage(
                            model = theme.imageUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = (theme?.primaryHex ?: "#C5A059").toColor(),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme?.name ?: "테마를 불러오는 중",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (theme?.isDefault == true) "기본 테마" else "적용 중",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(120.dp))
    }
}
