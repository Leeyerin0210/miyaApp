package com.nemuria.miya.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.R
import com.nemuria.miya.ui.components.SoftBadge
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.SoftPillButton
import com.nemuria.miya.ui.components.SoftSectionHeader
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onNavigate: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()

    HomeContent(
        uiState = uiState,
        onToggleBroadcastAlarm = viewModel::toggleBroadcastAlarm,
        onNavigate = onNavigate,
    )
}

@Composable
fun HomeContent(
    uiState: HomeUiState,
    onToggleBroadcastAlarm: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
) {
    val colors = MiyaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // 1. 히어로 영역: 캐릭터 이미지 + 상단 바 + 함께한 날 카운터
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp),
        ) {
            if (uiState.mainImageUrl != null) {
                AsyncImage(
                    model = uiState.mainImageUrl,
                    contentDescription = "Miya Main Image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            // 배경으로 자연스럽게 녹아드는 하단 그라데이션
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.background.copy(alpha = 0.4f),
                                colors.background,
                            ),
                            startY = 900f,
                        ),
                    ),
            )

            Column(modifier = Modifier.statusBarsPadding()) {
                HomeTopBar(
                    vtuberName = uiState.vtuberName,
                    tagline = uiState.tagline,
                    onBellClick = { onNavigate("alarm") },
                    onSettingsClick = { onNavigate("profile") },
                )
            }

            DaysCounter(
                daysSinceMeeting = uiState.daysSinceMeeting,
                meetingStartText = uiState.meetingStartText,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, bottom = 16.dp),
            )
        }

        // 2. 미야의 한마디
        QuoteCard(
            quote = uiState.quote,
            modifier = Modifier
                .padding(start = 20.dp, end = 96.dp, top = 8.dp)
                .fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(20.dp))

        // 3. 다음 방송 카드
        NextBroadcastCard(
            nextBroadcast = uiState.nextBroadcast,
            alarmEnabled = uiState.broadcastAlarmEnabled,
            onToggleAlarm = onToggleBroadcastAlarm,
            onClick = { onNavigate("schedule") },
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        // 4. D-DAY 섹션
        if (uiState.ddays.isNotEmpty()) {
            SoftSectionHeader(
                title = "D-DAY",
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                uiState.ddays.take(2).forEach { dday ->
                    DDayCard(dday = dday, modifier = Modifier.weight(1f))
                }
            }
        }

        // 하단바에 가리지 않도록 여백
        Spacer(modifier = Modifier.height(120.dp))
    }
}

@Composable
private fun HomeTopBar(
    vtuberName: String,
    tagline: String,
    onBellClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // TODO: 로고 PNG(logo_miya)가 준비되면 Image로 교체
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = vtuberName,
                    fontFamily = FontFamily.Cursive,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    fontSize = 40.sp,
                    color = colors.primary,
                )
                Text(
                    text = " ✦",
                    fontSize = 18.sp,
                    color = colors.secondary,
                )
            }
            Text(
                text = tagline,
                fontSize = 12.sp,
                color = colors.secondary,
                letterSpacing = 0.5.sp,
            )
        }
        Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = "알림",
            tint = colors.onSurfaceA,
            modifier = Modifier
                .padding(top = 8.dp)
                .size(26.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBellClick,
                ),
        )
        Spacer(modifier = Modifier.size(18.dp))
        Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = "설정",
            tint = colors.onSurfaceA,
            modifier = Modifier
                .padding(top = 8.dp)
                .size(26.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onSettingsClick,
                ),
        )
    }
}

@Composable
private fun DaysCounter(
    daysSinceMeeting: Long,
    meetingStartText: String,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    Column(modifier = modifier) {
        Text(
            text = "미야와 함께한",
            fontSize = 18.sp,
            color = colors.onSurfaceA,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$daysSinceMeeting",
                fontSize = 52.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                letterSpacing = 2.sp,
            )
            Text(
                text = "일째",
                fontSize = 24.sp,
                color = colors.onSurfaceA,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (meetingStartText.isNotEmpty()) {
            Text(
                text = "${meetingStartText}부터 함께했어요 📅",
                fontSize = 13.sp,
                color = colors.neutral,
            )
        }
    }
}

@Composable
private fun QuoteCard(
    quote: String,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    SoftCard(modifier = modifier, contentPadding = 16.dp) {
        Text(
            text = "❝",
            fontSize = 20.sp,
            color = colors.secondary,
        )
        Text(
            text = quote,
            fontSize = 15.sp,
            lineHeight = 23.sp,
            color = colors.onSurfaceA,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "- Miya ♡",
            fontFamily = FontFamily.Cursive,
            fontStyle = FontStyle.Italic,
            fontSize = 14.sp,
            color = colors.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NextBroadcastCard(
    nextBroadcast: NextBroadcastUi?,
    alarmEnabled: Boolean,
    onToggleAlarm: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    SoftCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SoftBadge(text = "LIVE", icon = Icons.Outlined.Notifications)
                    Text(
                        text = "다음 방송 예정",
                        fontSize = 13.sp,
                        color = colors.neutral,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (nextBroadcast != null) {
                    Text(
                        text = "${nextBroadcast.dayText} ${nextBroadcast.timeText}",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurfaceA,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = nextBroadcast.title,
                        fontSize = 13.sp,
                        color = colors.onSurfaceB,
                    )
                } else {
                    Text(
                        text = "예정된 방송이 없어요",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.neutral,
                    )
                }
            }
            SoftPillButton(
                text = if (alarmEnabled) "알림 켜짐" else "알림 꺼짐",
                icon = Icons.Outlined.Notifications,
                active = alarmEnabled,
                onClick = onToggleAlarm,
            )
        }
    }
}

@Composable
private fun DDayCard(
    dday: HomeDDayUi,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    SoftCard(modifier = modifier, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = dday.emoji, fontSize = 14.sp)
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = dday.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceA,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = dday.dateText,
            fontSize = 12.sp,
            color = colors.neutral,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (dday.daysLeft == 0L) "D-DAY" else "D-${dday.daysLeft}",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            Image(
                painter = painterResource(id = dday.imageRes),
                contentDescription = null,
                modifier = Modifier.size(52.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HomeContentPreview() {
    MiyaTheme {
        HomeContent(
            uiState = HomeUiState(
                daysSinceMeeting = 238,
                meetingStartText = "2024.10.25",
                quote = "오늘도 잘해냈어,\n정말 대단해!",
                nextBroadcast = NextBroadcastUi("오늘", "오후 8:00", "미야의 저녁 수다 방송 ♥"),
                broadcastAlarmEnabled = true,
                ddays = listOf(
                    HomeDDayUi("🎂", "미야 생일", "2025.08.15 (금)", 32, R.drawable.img_dday_birthday),
                    HomeDDayUi("🎤", "3D 라이브", "2025.09.21 (일)", 69, R.drawable.img_dday_live),
                ),
            ),
        )
    }
}
