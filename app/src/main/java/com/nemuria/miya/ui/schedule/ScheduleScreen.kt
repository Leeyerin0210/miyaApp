package com.nemuria.miya.ui.schedule

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.ui.components.GradientDivider
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WeekDayLabels = listOf("월", "화", "수", "목", "금", "토", "일")
// "11월 30일 (월)"은 길어서 "11.30"으로 줄였다.
private val SelectedDateFormatter = DateTimeFormatter.ofPattern("M.d", Locale.KOREAN)
// 온리유처럼 "오후 8:00". 24시간제보다 한눈에 읽힌다.
private val TimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val schedules by viewModel.schedules.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    BackHandler(onBack = onBack)

    if (isLoading) {
        ScheduleSkeleton()
    } else {
        ScheduleContent(schedules = schedules)
    }
}

@Composable
private fun ScheduleSkeleton() {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.33f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.secondary.copy(alpha = 0.15f), Color.Transparent),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 40.dp)
                .padding(horizontal = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(180.dp)
                    .height(28.dp)
                    .background(colors.inkMuted.copy(alpha = 0.3f), RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(20.dp)
                    .background(colors.inkMuted.copy(alpha = 0.2f), RoundedCornerShape(4.dp)),
            )

            Spacer(Modifier.height(16.dp))
            GradientDivider(
                gradientColors = listOf(Color.Transparent, colors.inkMuted.copy(alpha = 0.3f), Color.Transparent),
                thickness = 2.dp,
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(24.dp),
                userScrollEnabled = false,
                contentPadding = PaddingValues(bottom = 140.dp),
            ) {
                items(7) {
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        Column(
                            modifier = Modifier.width(44.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .height(16.dp)
                                    .background(colors.inkMuted.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(colors.inkMuted.copy(alpha = 0.3f), RoundedCornerShape(4.dp)),
                            )
                        }
                        Spacer(Modifier.width(16.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .background(colors.inkMuted.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.4f)
                                    .height(12.dp)
                                    .background(colors.inkMuted.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 스케줄 화면 본문. 온리유의 일정 화면 배치를 따르되, AI 관련 부분
 * (AI 관리 라벨, 주간 브리핑 카드, "채팅하면 AI가 추가" 안내)과 추가·삭제는 뺐다.
 * 미야의 일정은 관리자가 올리고 앱에서는 읽기만 한다.
 *
 * 화면은 세 칸이다.
 * 1. 위: 주간(펼치면 월간) 달력. 고정.
 * 2. 가운데: 날마다 이어 붙인 일정. **이 칸만 스크롤되고**, 전주·다음주로 끝없이 넘어간다.
 *    방송은 대개 하루에 하나라서 날마다 이어 붙였고, 달력과 서로 따라간다.
 *    방송이 없는 날이 이어지면 한 묶음으로 줄이되, 주가 바뀌는 월요일에서는 끊는다.
 *    아래 끝은 배경색으로 흐려져 다음 날이 점점 드러난다.
 *    - 스크롤하면 맨 위에 걸린 묶음이 달력에서 강조된다.
 *    - 달력에서 날짜를 누르면 그날이 든 묶음으로 스크롤된다.
 * 3. 아래: 다가오는 일정. 그 주가 끝난 뒤의 일정을 몇 개만. 고정.
 */
@Composable
fun ScheduleContent(
    schedules: List<StreamSchedule>,
) {
    val colors = MiyaTheme.colors
    val today = remember { LocalDate.now() }
    val schedulesByDate = remember(schedules) { schedules.groupBy { it.date } }

    var selectedDate by remember { mutableStateOf(today) }
    var isCalendarExpanded by remember { mutableStateOf(false) }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }

    val weekStart = selectedDate.minusDays(selectedDate.dayOfWeek.value.toLong() - 1)
    val weekDays = remember(weekStart) { (0..6).map { weekStart.plusDays(it.toLong()) } }
    val weekEnd = weekDays.last()

    // 오늘 앞뒤로 [WEEK_RANGE]주씩. 사실상 끝없이 스크롤된다.
    val groups = remember(today, schedulesByDate) {
        val firstMonday = today.minusDays(today.dayOfWeek.value.toLong() - 1).minusWeeks(WEEK_RANGE)
        (0 until WEEK_RANGE * 2 + 1).flatMap { w ->
            val monday = firstMonday.plusWeeks(w)
            groupWeek((0..6).map { monday.plusDays(it.toLong()) }, schedulesByDate)
        }
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = groups.indexOfFirst { today in it }.coerceAtLeast(0),
    )
    val scope = rememberCoroutineScope()
    // 달력을 눌러 스크롤하는 동안에는 지나가는 묶음으로 선택이 흔들리지 않게 막는다.
    var isJumping by remember { mutableStateOf(false) }

    // 목록 → 달력: 맨 위에 반 넘게 걸린 묶음을 고른다. 이미 그 묶음 안의 날을
    // 골라 두었다면(방송 없는 날을 달력에서 누른 경우) 그대로 둔다.
    LaunchedEffect(listState, groups) {
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            val top = visible.firstOrNull { it.offset + it.size / 2 > 0 } ?: visible.firstOrNull()
            top?.index
        }.collect { index ->
            if (isJumping || index == null) return@collect
            val group = groups.getOrNull(index) ?: return@collect
            if (selectedDate !in group) selectedDate = group.start
        }
    }

    // 고른 날이 바뀌면 월간 달력도 그 달로 넘긴다.
    LaunchedEffect(selectedDate) {
        currentMonth = YearMonth.from(selectedDate)
    }

    // 달력 → 목록.
    fun jumpTo(date: LocalDate) {
        val target = groups.indexOfFirst { date in it }
        if (target < 0) return
        isJumping = true
        selectedDate = date
        scope.launch {
            try {
                // 멀리 뛰면(월간 달력에서 몇 주 건너 누른 경우) 수십 칸을 굴러가지 않고 바로 옮긴다.
                if (kotlin.math.abs(target - listState.firstVisibleItemIndex) > 20) {
                    listState.scrollToItem(target)
                } else {
                    listState.animateScrollToItem(target)
                }
            } finally {
                isJumping = false
            }
        }
    }

    val monthDays = remember(currentMonth) {
        val firstDayOfMonth = currentMonth.atDay(1)
        val startOffset = firstDayOfMonth.dayOfWeek.value - 1
        val totalCells = startOffset + currentMonth.lengthOfMonth()
        val weeks = if (totalCells % 7 == 0) totalCells / 7 else totalCells / 7 + 1
        (0 until weeks * 7).map { firstDayOfMonth.plusDays((it - startOffset).toLong()) }
    }
    val scheduleDates = schedulesByDate.keys

    // 그 주가 끝난 뒤의 일정.
    val upcoming = schedules
        .filter { it.date.isAfter(weekEnd) }
        .sortedWith(compareBy({ it.date }, { it.startTime }))
        .take(UPCOMING_COUNT)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            // 바텀 탭이 아래 칸을 가리지 않게 띄운다.
            .padding(bottom = 96.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            MiyaTopBar(title = "스케줄")
            Spacer(Modifier.height(TopBarGap))
            CalendarArea(
                isExpanded = isCalendarExpanded,
                onToggleExpanded = { isCalendarExpanded = !isCalendarExpanded },
                weekDays = weekDays,
                monthDays = monthDays,
                currentMonth = currentMonth,
                selectedDate = selectedDate,
                scheduleDatesInWeek = scheduleDates,
                scheduleDatesInMonth = scheduleDates,
                onPrevWeek = { jumpTo(selectedDate.minusWeeks(1)) },
                onNextWeek = { jumpTo(selectedDate.plusWeeks(1)) },
                onPrevMonth = { currentMonth = currentMonth.minusMonths(1) },
                onNextMonth = { currentMonth = currentMonth.plusMonths(1) },
                onDateSelect = { jumpTo(it) },
            )
        }

        HorizontalDivider(color = colors.ink.copy(alpha = 0.06f))

        // 일정 목록. 남은 높이를 다 쓰고, 이 칸 안에서만 스크롤된다.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // 좌우 여백을 contentPadding으로 두어야 카드 그림자가 가장자리에서 잘리지 않는다.
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp),
            ) {
                itemsIndexed(groups, key = { _, group -> group.start.toEpochDay() }) { i, group ->
                    DaySection(
                        group = group,
                        isSelected = selectedDate in group,
                        prevHasBroadcast = groups.getOrNull(i - 1)?.schedules?.isNotEmpty() == true,
                    )
                }
            }
            // 구분선 바로 위를 배경색으로 흐린다. 다음 날이 툭 잘리지 않고 점점 드러난다.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, colors.background)),
                    ),
            )
        }

        // 이번 주와 다가오는 일정을 가르는 줄.
        GradientDivider(
            gradientColors = listOf(Color.Transparent, colors.primary, Color.Transparent),
            thickness = 2.dp,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        // 다가오는 일정 칸은 늘 두 줄 높이로 비워 둔다. 일정 수에 따라 위 칸이
        // 늘었다 줄었다 하면 주를 넘길 때마다 화면이 출렁인다.
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = colors.secondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "다가오는 일정",
                        fontSize = 13.sp,
                        color = colors.ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().height(UpcomingAreaHeight)) {
                    if (upcoming.isEmpty()) {
                        EmptyNotice(
                            text = "다가오는 일정이 없어요",
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        // 칸을 똑같이 나눠 한 줄씩 채운다. 하나뿐이면 아래 칸은 빈 채로 둔다.
                        Column(modifier = Modifier.fillMaxSize()) {
                            repeat(UPCOMING_COUNT) { i ->
                                val schedule = upcoming.getOrNull(i)
                                if (schedule != null) {
                                    UpcomingItem(schedule = schedule, modifier = Modifier.weight(1f))
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
        }
    }
}

private const val UPCOMING_COUNT = 2

// 목록이 오늘 앞뒤로 품는 주 수. 5년씩이면 사실상 끝이 없다.
private const val WEEK_RANGE = 260L

// 한 줄에 88dp씩 두 줄. 앱 글꼴은 줄 높이가 커서 72dp로 잡으면 두 번째 줄이 잘린다.
private val UpcomingAreaHeight = 176.dp

/**
 * 목록의 한 칸. 방송이 있는 날은 하루 하나씩, 방송이 없는 날은 이어진 만큼 묶는다.
 * [schedules]가 비어 있으면 방송 없는 묶음이다.
 */
private data class DayGroup(
    val start: LocalDate,
    val end: LocalDate,
    val schedules: List<StreamSchedule>,
) {
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

private fun groupWeek(
    weekDays: List<LocalDate>,
    schedulesByDate: Map<LocalDate, List<StreamSchedule>>,
): List<DayGroup> {
    val groups = mutableListOf<DayGroup>()
    for (day in weekDays) {
        val daySchedules = schedulesByDate[day].orEmpty()
        val last = groups.lastOrNull()
        if (daySchedules.isEmpty() && last != null && last.schedules.isEmpty()) {
            groups[groups.lastIndex] = last.copy(end = day)
        } else {
            groups += DayGroup(day, day, daySchedules)
        }
    }
    return groups
}

/** 빈 칸 안내. 아이콘과 문구를 가운데에 둔다. 다가오는 일정과 방송 없는 날이 같이 쓴다. */
@Composable
private fun EmptyNotice(text: String, modifier: Modifier = Modifier, showIcon: Boolean = true) {
    val colors = MiyaTheme.colors
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (showIcon) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = colors.inkMuted.copy(alpha = 0.3f),
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            text = text,
            fontSize = 13.sp,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 한 묶음. 방송이 있는 날은 그날 일정을 타임라인으로 늘어놓고, 첫 줄 시간 위에 날짜를 적는다.
 * 방송 없는 묶음은 왼쪽에 날짜(범위)를, 오른쪽 가운데에 안내를 둔다. 선은 여기서 끊긴다.
 *
 * [prevHasBroadcast]는 바로 위 묶음이 방송인지. 그래야 날을 넘어서도 세로선이 이어진다.
 * 아래쪽 선은 늘 그어서, 방송 없는 날이 뒤따라도 점으로 끝나 보이지 않게 한다.
 */
@Composable
private fun DaySection(
    group: DayGroup,
    isSelected: Boolean,
    prevHasBroadcast: Boolean,
) {
    val colors = MiyaTheme.colors
    if (group.schedules.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(TimeColumnWidth),
                horizontalAlignment = Alignment.Start,
            ) {
                val dateColor = if (isSelected) colors.primary else colors.inkMuted
                val weight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                Text(
                    text = group.start.format(DateLabelFormatter),
                    fontSize = 11.sp,
                    color = dateColor,
                    fontWeight = weight,
                    maxLines = 1,
                )
                if (group.end != group.start) {
                    Text(
                        text = "~ ${group.end.format(DateLabelFormatter)}",
                        fontSize = 11.sp,
                        color = dateColor,
                        fontWeight = weight,
                        maxLines = 1,
                    )
                }
            }
            EmptyNotice(
                text = "방송이 없어요",
                // 방송 없는 날은 자주 나와서 아이콘까지 달면 목록이 시끄럽다. 글자만 둔다.
                showIcon = false,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 18.dp),
            )
        }
        return
    }

    val items = group.schedules.filter { it.startTime == null } +
        group.schedules.filter { it.startTime != null }.sortedBy { it.startTime }
    Column(modifier = Modifier.fillMaxWidth()) {
        items.forEachIndexed { i, schedule ->
            TimelineItem(
                schedule = schedule,
                isUntimed = schedule.startTime == null,
                // 날짜는 그날 첫 줄에만.
                dateLabel = if (i == 0) group.start.format(DateLabelFormatter) else null,
                isSelected = isSelected,
                connectTop = i > 0 || prevHasBroadcast,
                // 다음 날 방송이 없어도 그날 선은 끝까지 긋는다. 점으로 끝나 보이지 않게.
                connectBottom = true,
            )
        }
    }
}

@Composable
private fun CalendarArea(
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    weekDays: List<LocalDate>,
    monthDays: List<LocalDate>,
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    scheduleDatesInWeek: Set<LocalDate>,
    scheduleDatesInMonth: Set<LocalDate>,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(isExpanded) {
                var dragAccumulator = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onDragEnd = {
                        if (dragAccumulator > 50) {
                            if (!isExpanded) onToggleExpanded()
                        } else if (dragAccumulator < -50) {
                            if (isExpanded) onToggleExpanded()
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccumulator += dragAmount
                    },
                )
            }
            .pointerInput(isExpanded) {
                var dragAccumulator = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onDragEnd = {
                        if (dragAccumulator > 50) {
                            if (isExpanded) onPrevMonth() else onPrevWeek()
                        } else if (dragAccumulator < -50) {
                            if (isExpanded) onNextMonth() else onNextWeek()
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulator += dragAmount
                    },
                )
            },
    ) {
        AnimatedContent(
            targetState = isExpanded,
            transitionSpec = {
                if (targetState) {
                    slideInVertically { height -> -height } + fadeIn() togetherWith
                        slideOutVertically { height -> height } + fadeOut()
                } else {
                    slideInVertically { height -> height } + fadeIn() togetherWith
                        slideOutVertically { height -> -height } + fadeOut()
                }
            },
            label = "CalendarAnimation",
        ) { expanded ->
            if (expanded) {
                MonthCalendar(
                    monthDays = monthDays,
                    currentMonth = currentMonth,
                    selectedDate = selectedDate,
                    scheduleDates = scheduleDatesInMonth,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth,
                    onDateSelect = onDateSelect,
                )
            } else {
                WeekStrip(
                    weekDays = weekDays,
                    selectedDate = selectedDate,
                    scheduleDates = scheduleDatesInWeek,
                    onPrevWeek = onPrevWeek,
                    onNextWeek = onNextWeek,
                    onDateSelect = onDateSelect,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleExpanded,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = "달력 확장/축소",
                tint = colors.inkMuted,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun WeekStrip(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    scheduleDates: Set<LocalDate>,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevWeek, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.ChevronLeft,
                contentDescription = "이전 주",
                tint = colors.inkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            weekDays.forEachIndexed { index, date ->
                val isSelected = date == selectedDate
                val isToday = date == LocalDate.now()
                val hasSchedule = date in scheduleDates
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) colors.primary else Color.Transparent,
                    animationSpec = tween(200),
                    label = "weekDayBg",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onDateSelect(date) },
                        )
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        text = WeekDayLabels[index],
                        fontSize = 10.sp,
                        color = if (isSelected) colors.background else colors.inkMuted,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = date.dayOfMonth.toString(),
                        fontSize = 15.sp,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            isSelected -> colors.background
                            isToday -> colors.primary
                            else -> colors.ink
                        },
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasSchedule) {
                                    if (isSelected) colors.background else colors.secondary
                                } else {
                                    Color.Transparent
                                },
                            ),
                    )
                }
            }
        }
        IconButton(onClick = onNextWeek, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "다음 주",
                tint = colors.inkMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun MonthCalendar(
    monthDays: List<LocalDate>,
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    scheduleDates: Set<LocalDate>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "이전 달",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = "${currentMonth.year}년 ${currentMonth.monthValue}월",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
            )
            IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "다음 달",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WeekDayLabels.forEach { label ->
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = colors.inkMuted,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        monthDays.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                week.forEach { date ->
                    val isSelected = date == selectedDate
                    val isToday = date == LocalDate.now()
                    val hasSchedule = date in scheduleDates
                    val isCurrentMonth = date.monthValue == currentMonth.monthValue
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) colors.primary else Color.Transparent,
                        animationSpec = tween(200),
                        label = "monthDayBg",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onDateSelect(date) },
                            )
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            fontSize = 15.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                isSelected -> colors.background
                                isToday -> colors.primary
                                isCurrentMonth -> colors.ink
                                else -> colors.inkMuted.copy(alpha = 0.5f)
                            },
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasSchedule) {
                                        if (isSelected) colors.background else colors.secondary
                                    } else {
                                        Color.Transparent
                                    },
                                ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

/**
 * 타임라인 한 줄. 왼쪽에 날짜와 시간, 가운데 점과 세로선, 오른쪽에 강조 막대가 붙은 카드.
 *
 * 온리유는 회색 판을 썼지만 미야의 기조대로 흰 카드에 옅은 그림자를 준다.
 * 시간이 없는 일정(휴방 등)은 강조색을 회색으로 낮춘다.
 *
 * 세로선은 줄 높이 전체에 그린다. 위아래 줄도 방송이면 [connectTop]/[connectBottom]으로
 * 선을 이어, 방송이 이어지는 동안 한 줄로 흐르게 한다. 줄 사이 간격도 줄 안에 넣어야
 * 선이 끊기지 않는다.
 */
@Composable
private fun TimelineItem(
    schedule: StreamSchedule,
    isUntimed: Boolean = false,
    dateLabel: String? = null,
    isSelected: Boolean = false,
    connectTop: Boolean = false,
    connectBottom: Boolean = false,
) {
    val colors = MiyaTheme.colors
    val timeText = schedule.startTime?.format(TimeFormatter) ?: "미정"
    val accentColor = if (isUntimed) colors.inkMuted else colors.primary
    val railColor = colors.primary.copy(alpha = 0.25f)
    // 분류와 설명을 한 줄로 묶는다. 온리유의 장소 줄 자리를 분류가 대신한다.
    val subText = listOfNotNull(
        schedule.category?.takeIf { it.isNotBlank() },
        schedule.description?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val x = (TimeColumnWidth + RailGap + RailWidth / 2).toPx()
                val dotY = RailDotCenter.toPx()
                val stroke = 2.dp.toPx()
                if (connectTop) {
                    drawLine(railColor, Offset(x, 0f), Offset(x, dotY), stroke)
                }
                if (connectBottom) {
                    drawLine(railColor, Offset(x, dotY), Offset(x, size.height), stroke)
                }
                drawCircle(accentColor, radius = 4.dp.toPx(), center = Offset(x, dotY))
            },
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .width(TimeColumnWidth)
                .padding(top = 16.dp),
            // 왼쪽 정렬. 글자가 '다가오는 일정'의 시계 아이콘과 같은 선에서 시작한다.
            horizontalAlignment = Alignment.Start,
        ) {
            dateLabel?.let {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    color = if (isSelected) colors.primary else colors.inkMuted,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Text(
                text = timeText,
                fontSize = 11.sp,
                color = if (isUntimed) colors.inkMuted else colors.secondary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(RailGap + RailWidth + RailGap))
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 2.dp,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = schedule.title,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ink,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subText.isNotEmpty()) {
                        Text(
                            text = subText,
                            color = colors.inkMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// 타임라인 왼쪽 칸 폭. "12월 12일 (토)"가 한 줄에 들어가야 한다.
private val TimeColumnWidth = 84.dp
private val RailGap = 10.dp
private val RailWidth = 8.dp
// 점의 세로 위치. 왼쪽 칸 첫 줄(날짜) 가운데쯤.
private val RailDotCenter = 24.dp

private val DateLabelFormatter = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)

@Composable
private fun UpcomingItem(schedule: StreamSchedule, modifier: Modifier = Modifier) {
    val colors = MiyaTheme.colors
    val dateText = schedule.date.format(SelectedDateFormatter)
    val timeText = schedule.startTime?.format(TimeFormatter) ?: "시간 미정"
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            // 칸 높이가 정해져 있을 때 가운데에 앉도록 세로를 채운다.
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = schedule.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$dateText · $timeText",
                    fontSize = 11.sp,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ScheduleContentPreview() {
    val mockSchedules = listOf(
        StreamSchedule(
            id = "1",
            date = LocalDate.now(),
            startTime = LocalTime.of(19, 0),
            category = "게임",
            title = "미야의 종합 게임 방송",
            description = "오늘은 공포 게임을 해볼 거에요!",
            isAlarmEnabled = true,
        ),
        StreamSchedule(
            id = "2",
            date = LocalDate.now(),
            startTime = LocalTime.of(22, 0),
            category = "잡담",
            title = "편안한 라디오 시간",
            description = "자기 전에 같이 수다 떨어요",
            isAlarmEnabled = false,
        ),
        StreamSchedule(
            id = "3",
            date = LocalDate.now().plusDays(1),
            startTime = null,
            category = "휴방",
            title = "오늘은 개인 일정 날이에요",
            description = "다음 방송에서 만나요!",
        ),
    )

    MiyaTheme {
        ScheduleContent(
            schedules = mockSchedules,
        )
    }
}

// =================================================================
// 조각 프리뷰 — 화면 전체는 위의 ScheduleContentPreview로 본다.
// =================================================================

private val previewToday: LocalDate = LocalDate.of(2026, 8, 13)

private val previewSchedule = StreamSchedule(
    id = "s1",
    date = previewToday,
    startTime = LocalTime.of(20, 0),
    title = "팰월드 같이 해요",
    description = "오랜만에 팰월드!",
    category = "게임",
)

@Preview(showBackground = true, name = "주간 스트립")
@Composable
private fun WeekStripPreview() {
    MiyaTheme {
        WeekStrip(
            weekDays = (0..6).map { previewToday.minusDays(3).plusDays(it.toLong()) },
            selectedDate = previewToday,
            scheduleDates = setOf(previewToday, previewToday.plusDays(2)),
            onPrevWeek = {},
            onNextWeek = {},
            onDateSelect = {},
        )
    }
}

@Preview(showBackground = true, name = "월간 달력", heightDp = 420)
@Composable
private fun MonthCalendarPreview() {
    MiyaTheme {
        MonthCalendar(
            monthDays = (0..34).map { YearMonth.from(previewToday).atDay(1).minusDays(3).plusDays(it.toLong()) },
            currentMonth = YearMonth.from(previewToday),
            selectedDate = previewToday,
            scheduleDates = setOf(previewToday, previewToday.plusDays(5)),
            onPrevMonth = {},
            onNextMonth = {},
            onDateSelect = {},
        )
    }
}

@Preview(showBackground = true, name = "타임라인 한 줄")
@Composable
private fun TimelineItemPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            TimelineItem(schedule = previewSchedule, dateLabel = "8월 13일 (목)", isSelected = true, connectBottom = true)
            TimelineItem(
                schedule = previewSchedule.copy(startTime = null, category = "휴방", title = "개인 일정"),
                isUntimed = true,
                dateLabel = "8월 14일 (금)",
                connectTop = true,
            )
        }
    }
}

@Preview(showBackground = true, name = "다가오는 일정")
@Composable
private fun UpcomingItemPreview() {
    MiyaTheme { UpcomingItem(schedule = previewSchedule.copy(date = previewToday.plusDays(9))) }
}

@Preview(showBackground = true, name = "불러오는 중", heightDp = 480)
@Composable
private fun ScheduleSkeletonPreview() {
    MiyaTheme { ScheduleSkeleton() }
}

@Preview(showBackground = true, name = "일정 없음", heightDp = 480)
@Composable
private fun ScheduleContentEmptyPreview() {
    MiyaTheme { ScheduleContent(schedules = emptyList()) }
}
