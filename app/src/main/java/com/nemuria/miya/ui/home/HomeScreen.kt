package com.nemuria.miya.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.ui.components.SoftBadge
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.SoftPillButton
import com.nemuria.miya.ui.components.SoftSectionHeader
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()

    HomeContent(
        uiState = uiState,
        onToggleBroadcastAlarm = viewModel::toggleBroadcastAlarm,
        onNavigate = onNavigate,
        onboardingStep = onboardingStep,
        onOnboardingTargetPositioned = onOnboardingTargetPositioned,
    )
}

@Composable
fun HomeContent(
    uiState: HomeUiState,
    onToggleBroadcastAlarm: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val colors = MiyaTheme.colors

    // 스크롤 없이 한 화면에 담기도록: 히어로가 남는 공간을 모두 차지(weight)하고,
    // 나머지 섹션은 고정 높이로 하단에 배치.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            // 하단바(BottomBar.kt: navigationBarsPadding() + height(64.dp))와 정확히 같은 만큼 띄워서
            // 기기의 제스처바 높이가 달라도 절대 가려지지 않게 한다.
            .navigationBarsPadding()
            .padding(bottom = 64.dp),
    ) {
        // 1. 히어로 영역: 캐릭터 이미지 + 상단 바 + 함께한 날 카운터
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coordinates ->
                    if (onboardingStep == OnboardingStep.HomeIntro) {
                        onOnboardingTargetPositioned(coordinates.boundsInRoot())
                    }
                },
        ) {
            // 항상 존재하는 베이스 레이어: 사진이 있어야 할 자리는 테마 primary 컬러.
            // 실제 사진이 로드되면 이 위를 그대로 덮으므로, 사진 유무와 무관하게
            // 하단 페이드는 always 배경색으로 자연스럽게 이어짐.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.primary),
            )
            if (uiState.mainImageUrl != null) {
                AsyncImage(
                    model = uiState.mainImageUrl,
                    contentDescription = "Miya Main Image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            // 히어로 하단이 페이지 배경(흰색)으로 자연스럽게 녹아드는 그라데이션
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.55f to Color.Transparent,
                                1f to colors.background,
                            ),
                        ),
                    ),
            )

            Column(modifier = Modifier.statusBarsPadding()) {
                HomeTopBar(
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

        // 2. 다음 방송 카드
        NextBroadcastCard(
            nextBroadcast = uiState.nextBroadcast,
            alarmEnabled = uiState.broadcastAlarmEnabled,
            onToggleAlarm = onToggleBroadcastAlarm,
            onClick = { onNavigate("schedule") },
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    if (onboardingStep == OnboardingStep.HomeBroadcast) {
                        onOnboardingTargetPositioned(coordinates.boundsInRoot())
                    }
                },
        )

        // 3. D-DAY 섹션
        if (uiState.ddays.isNotEmpty()) {
            SoftSectionHeader(
                title = "D-DAY",
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 제목 줄 수가 다르면 카드 높이가 어긋나 한쪽만 짧게 보인다.
                    // 둘 중 더 높은 쪽에 맞춰 나란히 세운다.
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                uiState.ddays.take(2).forEach { dday ->
                    DDayCard(
                        dday = dday,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HomeTopBar(
    onBellClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = "알림",
            tint = colors.ink,
            modifier = Modifier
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
            tint = colors.ink,
            modifier = Modifier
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
            color = colors.ink,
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
                color = colors.ink,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (meetingStartText.isNotEmpty()) {
            Text(
                text = "${meetingStartText}부터 함께했어요 📅",
                fontSize = 13.sp,
                color = colors.inkMuted,
            )
        }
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
                        color = colors.inkMuted,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (nextBroadcast != null) {
                    Text(
                        text = "${nextBroadcast.dayText} ${nextBroadcast.timeText}",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = nextBroadcast.title,
                        fontSize = 13.sp,
                        color = colors.ink,
                    )
                } else {
                    Text(
                        text = "예정된 방송이 없어요",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkMuted,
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
        Row(verticalAlignment = Alignment.Top) {
            Text(text = dday.emoji, fontSize = 14.sp)
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = dday.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                // 카드 하나가 화면 절반이라 제목이 길면 흘러넘친다. 두 줄까지
                // 허용하고 그보다 길면 줄인다.
                //
                // 항상 두 줄을 차지하게 고정하는 것이 중요하다. 제목이 한 줄인
                // 카드와 두 줄인 카드가 나란히 서면 그 아래 날짜와 D-N의 높이가
                // 서로 어긋나 보인다.
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // 한국어 기본 줄바꿈은 글자 단위여서 "기념일!"이 "기념"과 "일!"로
                // 갈라졌다. WordBreak.Phrase가 어절 경계에서만 끊게 한다.
                //
                // 전략은 Simple이어야 한다. LineBreak.Heading은 Balanced라 두 줄
                // 길이를 맞추려고 일부러 가운데를 자르고, 그래서 "미야의 1주"와
                // "년 기념일!"로 쪼개졌다.
                //
                // style에 새 TextStyle을 넘기면 LocalTextStyle을 병합하지 않고
                // 통째로 갈아치운다. 그러면 테마가 깔아 둔 fontFamily까지 날아가
                // 이 줄만 기본 폰트로 나온다. 반드시 현재 스타일에서 복사한다.
                style = LocalTextStyle.current.copy(
                    lineBreak = LineBreak(
                        strategy = LineBreak.Strategy.Simple,
                        strictness = LineBreak.Strictness.Normal,
                        wordBreak = LineBreak.WordBreak.Phrase,
                    ),
                    // Phrase는 텍스트 로케일이 한국어·일본어일 때만 동작한다.
                    // 기기 로케일이 영어면 그냥 무시된다. 이 앱은 한국어 전용이라
                    // 기기 설정과 무관하게 못 박는다.
                    localeList = LocaleList("ko-KR"),
                ),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = dday.dateText,
            fontSize = 12.sp,
            color = colors.inkMuted,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (dday.daysLeft == 0L) "D-DAY" else "D-${dday.daysLeft}",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                // 절대 줄바꿈하면 안 되는 자리다. D-198이 "D-19"와 "8"로
                // 쪼개져 두 줄로 나오고 있었다.
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            // 이미지가 없어도 AsyncImage가 52dp를 차지해, 숫자가 쓸 폭을 그만큼
            // 뺏기고 있었다. 있을 때만 그린다.
            if (dday.imageUrl != null) {
                AsyncImage(
                    model = dday.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                )
            }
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
                nextBroadcast = NextBroadcastUi("오늘", "오후 8:00", "미야의 저녁 수다 방송 ♥"),
                broadcastAlarmEnabled = true,
                ddays = listOf(
                    HomeDDayUi("🎂", "미야 생일", "2025.08.15 (금)", 32, null),
                    HomeDDayUi("🎤", "3D 라이브", "2025.09.21 (일)", 69, null),
                ),
            ),
        )
    }
}

// =================================================================
// 조각 프리뷰 — 화면 전체는 위의 HomeContentPreview로 본다.
// =================================================================

private val previewBroadcast = NextBroadcastUi(
    dayText = "오늘",
    timeText = "오후 8:00",
    title = "팰월드",
)

@Preview(showBackground = true, name = "홈 상단바")
@Composable
private fun HomeTopBarPreview() {
    MiyaTheme { HomeTopBar(onBellClick = {}, onSettingsClick = {}) }
}

@Preview(showBackground = true, name = "함께한 날")
@Composable
private fun DaysCounterPreview() {
    MiyaTheme {
        DaysCounter(daysSinceMeeting = 658, meetingStartText = "2024.10.25부터 함께했어요")
    }
}

@Preview(showBackground = true, name = "다음 방송 — 알림 켜짐")
@Composable
private fun NextBroadcastCardPreview() {
    MiyaTheme {
        NextBroadcastCard(
            nextBroadcast = previewBroadcast,
            alarmEnabled = true,
            onToggleAlarm = {},
            onClick = {},
        )
    }
}

@Preview(showBackground = true, name = "다음 방송 — 예정 없음")
@Composable
private fun NextBroadcastCardEmptyPreview() {
    MiyaTheme {
        NextBroadcastCard(
            nextBroadcast = null,
            alarmEnabled = false,
            onToggleAlarm = {},
            onClick = {},
        )
    }
}

@Preview(showBackground = true, name = "D-DAY 카드")
@Composable
private fun DDayCardPreview() {
    MiyaTheme {
        Row {
            DDayCard(
                dday = HomeDDayUi(
                    emoji = "🎉",
                    title = "미야의 1주년 기념일!",
                    dateText = "2026.09.06 (일)",
                    daysLeft = 24,
                    imageUrl = null,
                ),
            )
        }
    }
}
