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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Settings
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
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.PretendardTypography
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WeekDayLabels = listOf("월", "화", "수", "목", "금", "토", "일")
private val SelectedDateFormatter = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)
private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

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

@Composable
fun ScheduleContent(
    schedules: List<StreamSchedule>,
) {
    val colors = MiyaTheme.colors
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var weekOffset by remember { mutableStateOf(0L) }
    var monthOffset by remember { mutableStateOf(0L) }
    var isCalendarExpanded by remember { mutableStateOf(false) }

    val baseMonday = remember(weekOffset) {
        val today = LocalDate.now()
        today.minusDays(today.dayOfWeek.value.toLong() - 1).plusWeeks(weekOffset)
    }
    val weekDays = (0..6).map { baseMonday.plusDays(it.toLong()) }

    val currentMonth = remember(monthOffset) { YearMonth.now().plusMonths(monthOffset) }
    val monthDays = remember(currentMonth) {
        val firstDayOfMonth = currentMonth.atDay(1)
        val startOffset = firstDayOfMonth.dayOfWeek.value - 1
        val daysInMonth = currentMonth.lengthOfMonth()
        val totalCells = startOffset + daysInMonth
        val weeks = if (totalCells % 7 == 0) totalCells / 7 else totalCells / 7 + 1
        (0 until weeks * 7).map { firstDayOfMonth.plusDays((it - startOffset).toLong()) }
    }

    val scheduleDatesInWeek = weekDays
        .filter { day -> schedules.any { it.date == day && it.startTime != null } }
        .toSet()
    val scheduleDatesInMonth = monthDays
        .filter { day -> schedules.any { it.date == day && it.startTime != null } }
        .toSet()

    val schedulesOnSelectedDate = schedules.filter { it.date == selectedDate }
    val timedSchedules = schedulesOnSelectedDate.filter { it.startTime != null }.sortedBy { it.startTime }
    val isHiatusDay = timedSchedules.isEmpty()
    val hiatusSchedule = schedulesOnSelectedDate.firstOrNull { it.startTime == null }

    val upcoming = schedules
        .filter { it.startTime != null && it.date.isAfter(selectedDate) && it.date.isBefore(selectedDate.plusDays(8)) }
        .sortedBy { it.startTime }
        .take(3)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                // 다른 화면과 같은 20dp. 예전에는 이 화면만 16dp였고, top에
                // 16dp가 더 붙어 제목이 다른 화면보다 아래에서 시작했다.
                .padding(horizontal = 20.dp),
        ) {
            MiyaTopBar(title = "스케줄")

            Spacer(Modifier.height(TopBarGap))

            CalendarArea(
                isExpanded = isCalendarExpanded,
                onToggleExpanded = { isCalendarExpanded = !isCalendarExpanded },
                weekDays = weekDays,
                monthDays = monthDays,
                currentMonth = currentMonth,
                selectedDate = selectedDate,
                scheduleDatesInWeek = scheduleDatesInWeek,
                scheduleDatesInMonth = scheduleDatesInMonth,
                onPrevWeek = { weekOffset-- },
                onNextWeek = { weekOffset++ },
                onPrevMonth = { monthOffset-- },
                onNextMonth = { monthOffset++ },
                onDateSelect = { selectedDate = it },
            )

            Spacer(Modifier.height(16.dp))
            GradientDivider(
                gradientColors = listOf(Color.Transparent, colors.primary, Color.Transparent),
                thickness = 2.dp,
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 140.dp),
            ) {
                item {
                    SelectedDateHeader(
                        selectedDate = selectedDate,
                        scheduleCount = timedSchedules.size,
                    )
                }

                if (isHiatusDay) {
                    item { HiatusLine(schedule = hiatusSchedule) }
                } else {
                    items(timedSchedules, key = { it.id }) { schedule ->
                        ScheduleItem(schedule = schedule)
                    }
                }

                if (upcoming.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = colors.surfaceMuted)
                        Spacer(Modifier.height(16.dp))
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
                        Spacer(Modifier.height(10.dp))
                    }
                    items(upcoming, key = { "up_${it.id}" }) { schedule ->
                        UpcomingItem(schedule = schedule)
                    }
                }
            }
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

@Composable
private fun SelectedDateHeader(selectedDate: LocalDate, scheduleCount: Int) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = selectedDate.format(SelectedDateFormatter),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = colors.ink,
        )
        if (scheduleCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "${scheduleCount}개",
                    fontSize = 12.sp,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun HiatusLine(schedule: StreamSchedule?) {
    val colors = MiyaTheme.colors
    val text = if (schedule != null) {
        "${schedule.category ?: "휴방"} · ${schedule.title}"
    } else {
        "휴방이에요"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.inkMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ScheduleItem(
    schedule: StreamSchedule,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors

    SoftCard(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            schedule.startTime?.let { time ->
                Text(
                    text = time.format(TimeFormatter),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
            }
            schedule.category?.let { CategoryTag(it) }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = schedule.title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = colors.ink,
        )

        schedule.description?.let {
            Text(
                text = it,
                fontSize = 13.sp,
                color = colors.ink,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun UpcomingItem(schedule: StreamSchedule) {
    val colors = MiyaTheme.colors
    val dateText = schedule.date.format(SelectedDateFormatter)
    val timeText = schedule.startTime?.format(TimeFormatter) ?: "시간 미정"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .padding(14.dp),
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

@Composable
private fun CategoryTag(category: String) {
    val colors = MiyaTheme.colors
    Surface(
        shape = CircleShape,
        color = colors.primary.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.2f)),
    ) {
        Text(
            text = category,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = colors.primary,
            fontWeight = FontWeight.Bold,
            style = PretendardTypography.labelMedium,
        )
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

@Preview(showBackground = true, name = "선택한 날짜 머리글")
@Composable
private fun SelectedDateHeaderPreview() {
    MiyaTheme {
        Column {
            SelectedDateHeader(selectedDate = previewToday, scheduleCount = 2)
            SelectedDateHeader(selectedDate = previewToday, scheduleCount = 0)
        }
    }
}

@Preview(showBackground = true, name = "일정 한 줄")
@Composable
private fun ScheduleItemPreview() {
    MiyaTheme {
        Column {
            ScheduleItem(schedule = previewSchedule)
            ScheduleItem(schedule = previewSchedule.copy(startTime = null, category = null, description = null))
        }
    }
}

@Preview(showBackground = true, name = "다가오는 일정")
@Composable
private fun UpcomingItemPreview() {
    MiyaTheme { UpcomingItem(schedule = previewSchedule.copy(date = previewToday.plusDays(3))) }
}

@Preview(showBackground = true, name = "휴방 줄")
@Composable
private fun HiatusLinePreview() {
    MiyaTheme {
        Column {
            HiatusLine(schedule = null)
            HiatusLine(schedule = previewSchedule.copy(title = "휴방", startTime = null))
        }
    }
}

@Preview(showBackground = true, name = "분류 태그")
@Composable
private fun CategoryTagPreview() {
    MiyaTheme {
        Row {
            CategoryTag(category = "게임")
            CategoryTag(category = "저챗")
        }
    }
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
