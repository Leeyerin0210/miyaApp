package com.nemuria.miya.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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
import com.nemuria.miya.domain.model.DateSource
import com.nemuria.miya.ui.components.SoftBadge
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.SoftPillButton
import com.nemuria.miya.ui.components.rememberIsTwoPaneWindow
import com.nemuria.miya.ui.components.SoftSectionHeader
import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.openChzzkChannel
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    // 앱이 뒤로 가면 구독을 끊어 LIVE 리스너가 내려가게 한다(HomeViewModel.isLive 참고).
    val isLive by viewModel.isLive.collectAsStateWithLifecycle()

    HomeContent(
        uiState = uiState.copy(isLive = isLive),
        onToggleBroadcastAlarm = viewModel::toggleBroadcastAlarm,
        onAnswerFollowOffer = viewModel::answerFollowOffer,
        onUseFollowDate = viewModel::useFollowDate,
        onPickCustomDate = viewModel::pickCustomDate,
        onNavigate = onNavigate,
        onboardingStep = onboardingStep,
        onOnboardingTargetPositioned = onOnboardingTargetPositioned,
    )
}

@Composable
fun HomeContent(
    uiState: HomeUiState,
    onToggleBroadcastAlarm: () -> Unit = {},
    onAnswerFollowOffer: (Boolean) -> Unit = {},
    onUseFollowDate: () -> Unit = {},
    onPickCustomDate: (LocalDate) -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onboardingStep: OnboardingStep? = null,
    onOnboardingTargetPositioned: (Rect) -> Unit = {},
) {
    val colors = MiyaTheme.colors
    var showDateSheet by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    uiState.followOfferDateText?.let { dateText ->
        AlertDialog(
            onDismissRequest = { onAnswerFollowOffer(false) },
            title = { Text("팔로우 날짜($dateText)로 바꿀까요?") },
            confirmButton = { TextButton(onClick = { onAnswerFollowOffer(true) }) { Text("바꾸기") } },
            dismissButton = { TextButton(onClick = { onAnswerFollowOffer(false) }) { Text("그대로 두기") } },
        )
    }
    if (showDateSheet) {
        DateAnchorSheet(
            canUseFollow = uiState.canUseFollow,
            onUseFollow = {
                onUseFollowDate()
                showDateSheet = false
            },
            onPickDate = {
                showDateSheet = false
                showDatePicker = true
            },
            onDismiss = { showDateSheet = false },
        )
    }
    if (showDatePicker) {
        val today = remember { LocalDate.now() }
        CustomDatePickerDialog(
            initial = uiState.meetingStartText.takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it, DateTimeFormatter.ofPattern("yyyy.MM.dd")) }.getOrNull() }
                ?: today,
            today = today,
            onPicked = {
                onPickCustomDate(it)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    val context = LocalContext.current
    val twoPane = rememberIsTwoPaneWindow()

    // 1. 히어로 영역: 캐릭터 이미지 + 상단 바 + 함께한 날 카운터
    val hero: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier = modifier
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
                dateSource = uiState.dateSource,
                onDateClick = { showDateSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, bottom = 16.dp),
            )
        }
    }

    // 2. 다음 방송 카드
    val broadcastCard: @Composable (Modifier) -> Unit = { modifier ->
        NextBroadcastCard(
            nextBroadcast = uiState.nextBroadcast,
            alarmEnabled = uiState.broadcastAlarmEnabled,
            isLive = uiState.isLive,
            onToggleAlarm = onToggleBroadcastAlarm,
            onClick = {
                if (uiState.isLive) context.openChzzkChannel() else onNavigate("schedule")
            },
            modifier = modifier
                .onGloballyPositioned { coordinates ->
                    if (onboardingStep == OnboardingStep.HomeBroadcast) {
                        onOnboardingTargetPositioned(coordinates.boundsInRoot())
                    }
                },
        )
    }

    // 펼친 폴더블: 히어로는 한 칸처럼 위에 넓게 두고, 아래 카드 세 장을 한 줄에 놓는다.
    // 기념일·공지는 정사각형보다 살짝 넓게, 다음 방송이 남는 폭을 갖는다([SquareTailRow]).
    // 한 칸 배치를 그대로 쓰면 카드가 창 폭만큼 늘어나 빈 흰 판이 되고 두 줄을 차지해
    // 히어로가 줄어든다. 히어로를 왼쪽 칸에 세로로 세워 보기도 했는데, 이미지가
    // 좁고 긴 칸에 맞춰 잘리면서 얼굴만 크게 확대돼 버렸다(2026-12-11 에뮬레이터).
    if (twoPane) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                // 하단바 높이만큼 띄우는 이유는 한 칸 배치와 같다.
                .navigationBarsPadding()
                .padding(bottom = 64.dp),
        ) {
            hero(Modifier.fillMaxWidth().weight(1f))
            SquareTailRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 16.dp),
                spacing = 14.dp,
                minSquare = 150.dp,
                tailAspect = 1.2f,
                main = { cardModifier -> broadcastCard(cardModifier) },
                squares = listOf(
                    { cardModifier ->
                        val dday = uiState.ddays.firstOrNull()
                        if (dday != null) {
                            DDayCard(dday = dday, modifier = cardModifier)
                        } else {
                            Spacer(modifier = cardModifier)
                        }
                    },
                    { cardModifier ->
                        NoticeCard(
                            notice = uiState.latestNotice,
                            onClick = { onNavigate("notice") },
                            modifier = cardModifier,
                        )
                    },
                ),
            )
        }
        return
    }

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
        hero(Modifier.fillMaxWidth().weight(1f))

        broadcastCard(
            Modifier
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth(),
        )

        // 3. 기념일 한 장 + 공지 한 장
        //
        // 오른쪽은 공지가 고정으로 차지한다. 조건부로 나타났다 사라지면 유저가
        // 공지를 어디서 보는지 헷갈린다. 그 대가로 기념일은 하나만 보인다.
        //
        // 섹션 제목(D-DAY)은 없앴다. 두 카드가 서로 다른 것을 말하고, 각자
        // 자기가 무엇인지 안에 적고 있다.
        // 두 카드의 높이를 더 높은 쪽에 맞춘다. 예전에는 Row에
        // height(IntrinsicSize.Min)을 걸었는데, 이 앱의 글꼴은 줄 높이가 커서
        // 고유 높이가 실제보다 작게 잡혔다 — 기념일 카드 맨 아래의 "D-70"이
        // 반쯤 잘려 나왔다(2026-12-02 에뮬레이터). 지금은 먼저 실제로 재 보고
        // 그 높이로 다시 그린다.
        EqualHeightRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            spacing = 14.dp,
            first = { cardModifier ->
                val dday = uiState.ddays.firstOrNull()
                if (dday != null) {
                    DDayCard(dday = dday, modifier = cardModifier)
                } else {
                    // 기념일이 없어도 공지는 오른쪽 절반에 머물러야 한다.
                    Spacer(modifier = cardModifier)
                }
            },
            second = { cardModifier ->
                NoticeCard(
                    notice = uiState.latestNotice,
                    onClick = { onNavigate("notice") },
                    modifier = cardModifier,
                )
            },
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * 반씩 나눈 두 칸을 나란히 세우고, 높이를 둘 중 더 높은 쪽에 맞춘다.
 *
 * 한 번 실제로 재서 높이를 정한 뒤 그 높이로 다시 그린다. 고유 높이
 * (IntrinsicSize)에 기대지 않는 이유는 [HomeContent]의 주석에 있다.
 */
@Composable
private fun EqualHeightRow(
    spacing: androidx.compose.ui.unit.Dp,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.layout.SubcomposeLayout(modifier) { constraints ->
        val gap = spacing.roundToPx()
        val cellWidth = ((constraints.maxWidth - gap) / 2).coerceAtLeast(0)
        val loose = androidx.compose.ui.unit.Constraints(maxWidth = cellWidth, maxHeight = constraints.maxHeight)
        val height = listOf(
            subcompose("measureFirst") { first(Modifier) },
            subcompose("measureSecond") { second(Modifier) },
        ).flatten().maxOfOrNull { it.measure(loose).height } ?: 0
        val fixed = androidx.compose.ui.unit.Constraints.fixed(cellWidth, height)
        val left = subcompose("first") { first(Modifier.fillMaxSize()) }.map { it.measure(fixed) }
        val right = subcompose("second") { second(Modifier.fillMaxSize()) }.map { it.measure(fixed) }
        layout(constraints.maxWidth, height) {
            left.forEach { it.place(0, 0) }
            right.forEach { it.place(cellWidth + gap, 0) }
        }
    }
}

/**
 * 맨 앞 칸이 남는 폭을 다 갖고, 뒤 칸들은 높이에 [tailAspect]를 곱한 폭으로 세운다.
 *
 * 펼친 폴더블의 홈 카드 줄이다. 기념일·공지는 내용이 짧아 정사각형이면 충분하고,
 * 다음 방송은 시각·제목·알림 버튼이 가로로 늘어서므로 남는 폭을 준다. 딱 정사각형이면
 * "아직 공지가 없어요"가 두 줄로 꺾여 조금 옆으로 늘린다.
 *
 * 정사각형 한 변은 [minSquare]에서 시작해, 그 폭으로 쟀을 때 내용이 더 길면
 * 그 높이로 넓힌다. 폭이 바뀌면 줄바꿈이 바뀌니 몇 번 다시 잰다. 방송 카드가
 * 그보다 높아지면 줄 높이는 그쪽을 따르고, 그때만 뒤 칸이 세로로 길어진다.
 * 고유 높이(IntrinsicSize)에 기대지 않는 이유는 [HomeContent]의 주석에 있다.
 */
@Composable
private fun SquareTailRow(
    spacing: androidx.compose.ui.unit.Dp,
    minSquare: androidx.compose.ui.unit.Dp,
    tailAspect: Float,
    main: @Composable (Modifier) -> Unit,
    squares: List<@Composable (Modifier) -> Unit>,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.layout.SubcomposeLayout(modifier) { constraints ->
        val gap = spacing.roundToPx()
        val maxSide = ((constraints.maxWidth - gap * squares.size) / (squares.size * tailAspect + 1)).toInt().coerceAtLeast(0)
        var side = minSquare.roundToPx().coerceAtMost(maxSide)
        fun tailWidth(side: Int) = (side * tailAspect).toInt()
        repeat(3) { pass ->
            val loose = androidx.compose.ui.unit.Constraints(maxWidth = tailWidth(side))
            val needed = squares.mapIndexed { index, cell ->
                subcompose("measure$pass-$index") { cell(Modifier) }.maxOfOrNull { it.measure(loose).height } ?: 0
            }.maxOrNull() ?: 0
            side = maxOf(side, needed).coerceAtMost(maxSide)
        }
        val tail = tailWidth(side)
        val mainWidth = (constraints.maxWidth - (tail + gap) * squares.size).coerceAtLeast(0)
        val mainHeight = subcompose("measureMain") { main(Modifier) }
            .maxOfOrNull { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = mainWidth)).height } ?: 0
        val height = maxOf(side, mainHeight)
        val mainPlaceables = subcompose("main") { main(Modifier.fillMaxSize()) }
            .map { it.measure(androidx.compose.ui.unit.Constraints.fixed(mainWidth, height)) }
        val squarePlaceables = squares.mapIndexed { index, cell ->
            subcompose("square$index") { cell(Modifier.fillMaxSize()) }
                .map { it.measure(androidx.compose.ui.unit.Constraints.fixed(tail, height)) }
        }
        layout(constraints.maxWidth, height) {
            mainPlaceables.forEach { it.place(0, 0) }
            var x = mainWidth + gap
            squarePlaceables.forEach { cell ->
                cell.forEach { it.place(x, 0) }
                x += tail + gap
            }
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
    dateSource: DateSource = DateSource.FIRST_RUN,
    onDateClick: () -> Unit = {},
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(onClick = onDateClick)
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = meetingStartText,
                    fontSize = 13.sp,
                    color = colors.inkMuted,
                )
                when (dateSource) {
                    DateSource.FOLLOW -> {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(text = "팔로우", fontSize = 13.sp, color = colors.primary)
                    }
                    DateSource.CUSTOM -> {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "직접 고른 날짜",
                            tint = colors.inkMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    DateSource.FIRST_RUN -> Unit
                }
            }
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
    isLive: Boolean = false,
) {
    val colors = MiyaTheme.colors
    SoftCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isLive) SoftBadge(text = "LIVE", icon = Icons.Outlined.Notifications)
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
                    // 제목이 길면 두 줄에서 자른다. 펼친 폴더블에서는 이 카드가 기념일·공지와
                    // 한 줄에 서므로, 제목이 늘어나면 세 카드가 함께 커지고 위 이미지가 줄어든다.
                    // 전체 제목은 카드를 눌러 가는 스케줄에서 본다.
                    Text(
                        text = nextBroadcast.title,
                        fontSize = 13.sp,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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

/**
 * 공지 입구. [DDayCard]와 나란히 서므로 뼈대를 그대로 물려받는다.
 *
 * 제목의 줄 수를 두 줄로 고정하는 것이 중요하다. 한 줄인 카드와 두 줄인 카드가
 * 나란히 서면 그 아래 날짜와 마지막 줄의 높이가 서로 어긋나 보인다.
 *
 * [notice]가 null이면 아직 올라온 공지가 없다는 뜻이다. 자리는 고정이라 비울
 * 수 없으므로 안내 문구를 두고 눌리지 않게 한다.
 */
@Composable
private fun NoticeCard(
    notice: HomeNoticeUi?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    SoftCard(
        modifier = modifier,
        contentPadding = 16.dp,
        onClick = if (notice != null) onClick else null,
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(text = "📢", fontSize = 14.sp)
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = notice?.title ?: "아직 공지가 없어요",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (notice != null) colors.ink else colors.inkMuted,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // DDayCard와 같은 이유다 — 한국어 기본 줄바꿈은 글자 단위여서
                // 제목이 어절 가운데서 갈라진다. Phrase가 어절 경계에서만 끊는다.
                //
                // style에 새 TextStyle을 넘기면 LocalTextStyle을 병합하지 않고
                // 통째로 갈아치워, 테마가 깔아 둔 글꼴까지 날아간다. 반드시
                // 현재 스타일에서 복사한다.
                style = LocalTextStyle.current.copy(
                    lineBreak = LineBreak(
                        strategy = LineBreak.Strategy.Simple,
                        strictness = LineBreak.Strictness.Normal,
                        wordBreak = LineBreak.WordBreak.Phrase,
                    ),
                    localeList = LocaleList("ko-KR"),
                ),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = notice?.dateText ?: " ",
            fontSize = 12.sp,
            color = colors.inkMuted,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (notice != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "보러가기",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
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
        DaysCounter(daysSinceMeeting = 128, meetingStartText = "2025.08.03", dateSource = DateSource.FOLLOW)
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

@Preview(showBackground = true, name = "기념일 + 공지 나란히")
@Composable
private fun DDayAndNoticeCardPreview() {
    // 두 카드가 나란히 설 때 높이가 어긋나지 않는지 보는 자리다. 제목 줄 수가
    // 서로 다른 경우를 일부러 넣었다.
    MiyaTheme {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DDayCard(
                dday = HomeDDayUi(
                    emoji = "🎉",
                    title = "미야의 1주년 기념일!",
                    dateText = "2026.09.06 (일)",
                    daysLeft = 24,
                    imageUrl = null,
                ),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            NoticeCard(
                notice = HomeNoticeUi(title = "업데이트 안내", dateText = "2026.08.13"),
                onClick = {},
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Preview(showBackground = true, name = "공지 카드 — 공지 없음")
@Composable
private fun NoticeCardEmptyPreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(12.dp)) {
            NoticeCard(notice = null, onClick = {}, modifier = Modifier.weight(1f))
        }
    }
}

@Preview(showBackground = true, name = "공지 카드 — 긴 제목")
@Composable
private fun NoticeCardLongTitlePreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(12.dp)) {
            NoticeCard(
                notice = HomeNoticeUi(
                    title = "제목이 아주 길면 두 줄까지 보이고 그보다 길면 줄임표로 끝난다",
                    dateText = "2026.08.13",
                ),
                onClick = {},
                modifier = Modifier.weight(1f),
            )
        }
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
