package com.nemuria.miya.ui.alarm

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.widget.Toast
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.components.SoftPillButton
import com.nemuria.miya.ui.shop.lockBadgeText
import com.nemuria.miya.ui.theme.MiyaTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

// =================================================================
// 0. Calendar Dialog Component
// =================================================================
@Composable
fun MiyaCalendarDialog(
    initialDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val currentMonth = remember { YearMonth.now() }
    val startMonth = remember { currentMonth.minusMonths(1) }
    val endMonth = remember { currentMonth.plusMonths(12) }
    val firstDayOfWeek = remember { firstDayOfWeekFromLocale() }

    var selectedDate by remember { mutableStateOf(initialDate ?: LocalDate.now()) }

    val state = rememberCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = currentMonth,
        firstDayOfWeek = firstDayOfWeek,
    )

    Dialog(onDismissRequest = onDismissRequest) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MiyaTheme.colors.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = state.firstVisibleMonth.yearMonth.month.getDisplayName(
                        TextStyle.FULL,
                        Locale.getDefault(),
                    ) + " " + state.firstVisibleMonth.yearMonth.year,
                    style = MaterialTheme.typography.titleLarge,
                    color = MiyaTheme.colors.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp),
                )

                HorizontalCalendar(
                    state = state,
                    dayContent = { day ->
                        val isSelected = selectedDate == day.date
                        Day(day, isSelected) {
                            selectedDate = it.date
                        }
                    },
                    monthHeader = { month ->
                        val daysOfWeek = month.weekDays.first().map { it.date.dayOfWeek }
                        MonthHeader(daysOfWeek = daysOfWeek)
                    },
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        "취소",
                        modifier = Modifier
                            .clickable { onDismissRequest() }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MiyaTheme.colors.ink.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "확인",
                        modifier = Modifier
                            .clickable { onConfirm(selectedDate) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MiyaTheme.colors.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun Day(
    day: CalendarDay,
    isSelected: Boolean,
    onClick: (CalendarDay) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) MiyaTheme.colors.primary else Color.Transparent)
            .clickable(
                enabled = day.position == DayPosition.MonthDate,
                onClick = { onClick(day) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.date.dayOfMonth.toString(),
            color = when {
                isSelected -> MiyaTheme.colors.background
                day.position == DayPosition.MonthDate -> MiyaTheme.colors.ink
                else -> MiyaTheme.colors.ink.copy(alpha = 0.3f)
            },
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
fun MonthHeader(daysOfWeek: List<DayOfWeek>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (dayOfWeek in daysOfWeek) {
            Text(
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                text = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                color = MiyaTheme.colors.primary.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

// =================================================================
// 1. 커스텀 휠 피커의 핵심 UI 모듈 (완전 자율 제어 가능)
// =================================================================
/** 휠 한 칸의 높이. 선택 띠도 같은 높이라 [MiyaTimePicker]와 나눠 쓴다. */
private val WHEEL_ITEM_HEIGHT = 60.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomWheelPicker(
    items: List<String>,
    initialIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val itemHeight = WHEEL_ITEM_HEIGHT

    // 가운데 띠에 가장 가까운 칸이 선택된 칸이다.
    //
    // 예전에는 firstVisibleItemIndex로 정했다. 리스트 끝까지 스크롤하면 dp→px 반올림으로
    // 마지막 한 픽셀이 모자라, 마지막 칸이 가운데 와도 그 앞 칸이 선택된 채 남았다.
    // 두 칸뿐인 AM/PM은 PM이 늘 이 경우라, PM으로 넘겨도 강조와 저장 값이 AM이었다.
    val centerIndex by remember {
        derivedStateOf { wheelCenterIndex(listState.layoutInfo) ?: listState.firstVisibleItemIndex }
    }

    // 스크롤이 멈추거나 이동할 때 선택된 아이템 감지
    LaunchedEffect(listState) {
        snapshotFlow { centerIndex }.collect { index ->
            if (index in items.indices) {
                onItemSelected(index)
            }
        }
    }

    Box(
        modifier = modifier.height(itemHeight * 3), // 위, 중간(선택), 아래 총 3개 보임
        contentAlignment = Alignment.Center,
    ) {
        // 선택 띠는 세 휠 뒤에 하나로 깔린다 — MiyaTimePicker 참고.
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight), // 위아래 여백을 줘서 첫 아이템이 중앙에 오게 함
            // 휠 끝에 닿고 남은 드래그를 페이지로 넘기지 않는다. 넘기면 AM/PM처럼 짧은 휠을
            // 끄는 사이에 편집 화면 전체가 밑으로 밀려 내려갔다.
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(WheelKeepsScroll),
        ) {
            itemsIndexed(items) { index, item ->
                // 현재 스크롤 위치를 계산해 중앙에 있는 아이템인지 확인
                val isSelected = centerIndex == index

                Box(
                    modifier = Modifier
                        .height(itemHeight)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item,
                        // 선택된 항목만 키운다. 60sp는 한 칸(60dp)보다 커서 글자가
                        // 위아래로 삐져나갔고, 그래서 휠이 아니라 떠 있는 숫자로
                        // 보였다. 이웃도 너무 흐려 맥락이 없었다.
                        fontSize = if (isSelected) 46.sp else 22.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MiyaTheme.colors.primary
                        } else {
                            MiyaTheme.colors.inkMuted.copy(
                                alpha = 0.45f,
                            )
                        },
                        fontStyle = MaterialTheme.typography.titleLarge.fontStyle,
                    )
                }
            }
        }
    }
}

/**
 * 휠이 다 쓰지 못한 스크롤·플링을 여기서 먹는다. 부모(편집 화면의 verticalScroll)로
 * 올라가지 않게 해서, 휠을 끄는 동안 페이지가 움직이지 않는다.
 */
private object WheelKeepsScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        available.copy(x = 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        available.copy(x = 0f)
}

/**
 * 보이는 칸 중 가운데에 가장 가까운 칸의 번호. 보이는 칸이 없으면 null.
 *
 * 레이아웃 정보의 좌표는 앞쪽 contentPadding을 뺀 기준이라 [LazyListLayoutInfo.viewportStartOffset]가
 * 음수다. 뷰포트의 시작과 끝을 그대로 더해 반으로 나누면 화면 가운데가 된다.
 */
internal fun wheelCenterIndex(info: LazyListLayoutInfo): Int? {
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
}

// =================================================================
// 2. Miya 전용 타임 피커 (AM/PM, 시, 분 조합)
// =================================================================
@Composable
fun MiyaTimePicker(
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    // rememberUpdatedState: 콜백이 항상 최신 time/onTimeChange를 참조.
    // 피커를 재生성하지 않고도 stale closure 문제를 해결함.
    val currentTime by androidx.compose.runtime.rememberUpdatedState(time)
    val currentOnTimeChange by androidx.compose.runtime.rememberUpdatedState(onTimeChange)

    val isPm = time.hour >= 12
    val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
    val minute = time.minute

    val amPmItems = remember { listOf("AM", "PM") }
    val hourItems = remember { (1..12).map { String.format("%02d", it) } }
    val minuteItems = remember { (0..59).map { String.format("%02d", it) } }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // 선택 띠. 세 휠에 각각 그리지 않고 뒤에 하나로 깔아야 가운데 줄이
        // 끊기지 않고 이어진다.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WHEEL_ITEM_HEIGHT)
                .background(
                    color = MiyaTheme.colors.surfaceMuted,
                    shape = RoundedCornerShape(18.dp),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
        // AM/PM 선택기
        CustomWheelPicker(
            items = amPmItems,
            initialIndex = if (isPm) 1 else 0,
            onItemSelected = { index ->
                val t = currentTime          // 항상 최신값
                val newIsPm = index == 1
                val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
                val newHour24 =
                    if (newIsPm) (if (h12 == 12) 12 else h12 + 12)
                    else (if (h12 == 12) 0 else h12)
                currentOnTimeChange(LocalTime.of(newHour24, t.minute))
            },
            modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.weight(0.2f))

        // Hour 선택기
        CustomWheelPicker(
            items = hourItems,
            initialIndex = hour12 - 1,
            onItemSelected = { index ->
                val t = currentTime          // 항상 최신값
                val newHour12 = index + 1
                val newIsPm = t.hour >= 12
                val newHour24 =
                    if (newIsPm) (if (newHour12 == 12) 12 else newHour12 + 12)
                    else (if (newHour12 == 12) 0 else newHour12)
                currentOnTimeChange(LocalTime.of(newHour24, t.minute))
            },
            modifier = Modifier.weight(1f),
        )

        Text(":", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MiyaTheme.colors.primary)

        // Minute 선택기
        CustomWheelPicker(
            items = minuteItems,
            initialIndex = minute,
            onItemSelected = { index ->
                val t = currentTime          // 항상 최신값
                currentOnTimeChange(LocalTime.of(t.hour, index))
            },
                modifier = Modifier.weight(1f),
            )
        }
    }
}


// =================================================================
// 3. 실제 페이지
// =================================================================
@Composable
fun AlarmEditPage(
    alarm: MiyaAlarm,
    packVoicesMap: Map<VoicePack, List<VoiceAsset>>,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    packVideosMap: Map<VoicePack, List<VideoAsset>> = emptyMap(),
    preparingVideoId: String? = null,
    videoError: String? = null,
    /**
     * 지금 잠긴 보이스팩(팩 id → 구독 개월수). 이 팩의 목소리·영상은 새로 고를 수 없다.
     * 저장된 알람이 원래 쓰던 것은 남는다. null이면 아직 몰라서 새로 고르는 것을 모두 막는다.
     */
    lockedPacks: Map<String, Int>? = emptyMap(),
    onVideoSelected: (VideoAsset) -> Unit = {},
    onSave: (LocalTime, String, String?, Set<DayOfWeek>, LocalDate?, String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    onPlayToggle: (String, String) -> Unit,
    onBack: () -> Unit = {},
) {
    var title by remember(alarm.id, alarm.title) { mutableStateOf(alarm.title.orEmpty()) }
    var time by remember(alarm.id, alarm.time) { mutableStateOf(alarm.time) }
    var voiceId by remember(alarm.id, alarm.voiceId) { mutableStateOf(alarm.voiceId) }
    // 목소리와 영상은 배타적이다. videoId가 있으면 영상 알람.
    var videoId by remember(alarm.id, alarm.videoId) { mutableStateOf(alarm.videoId) }
    // 빈 문자열은 "영상을 고르기로 했지만 아직 안 골랐다"는 뜻이다. 그러니
    // 모드 판정은 null 여부만 본다 — 빈 문자열까지 목소리로 치면 영상을 눌러도
    // 토글이 목소리에 머물러, 목록은 펼쳐졌는데 표시는 반대인 상태가 된다.
    val isVideoMode = videoId != null
    var repeatDays by remember(alarm.id, alarm.repeatDays) { mutableStateOf(alarm.repeatDays) }
    var date by remember(alarm.id, alarm.date) { mutableStateOf(alarm.date) }
    var showCalendar by remember(alarm.id) { mutableStateOf(false) }
    var showVoiceSelection by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // 첫 컴포지션 여부 (페이지 진입 시 자동 트리거 방지)
    var isFirstTimeComposition by remember(alarm.id) { mutableStateOf(true) }

    // 사용자가 시간 휠을 돌릴 때만 체크 (첫 진입 시 스킵)
    LaunchedEffect(time) {
        if (isFirstTimeComposition) {
            isFirstTimeComposition = false
            return@LaunchedEffect
        }
        if (repeatDays.isNotEmpty()) return@LaunchedEffect  // 반복 알람 제외
        var targetDate = date ?: LocalDate.now()
        if (LocalDateTime.of(targetDate, time).isBefore(LocalDateTime.now())) {
            while (LocalDateTime.of(targetDate, time).isBefore(LocalDateTime.now())) {
                targetDate = targetDate.plusDays(1)
            }
            date = targetDate
            Toast.makeText(
                context,
                "이전 시간 알람은 작성할 수 없습니다\n${targetDate}로 자동 변경되었습니다",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    if (showCalendar) {
        MiyaCalendarDialog(
            initialDate = date,
            onConfirm = { picked ->
                // 날짜+시간 조합이 이전이면 유효한 날짜가 될 때까지 하루씩 앞당김
                var finalDate = picked
                if (LocalDateTime.of(finalDate, time).isBefore(LocalDateTime.now())) {
                    while (LocalDateTime.of(finalDate, time).isBefore(LocalDateTime.now())) {
                        finalDate = finalDate.plusDays(1)
                    }
                    Toast.makeText(
                        context,
                        "이전 시간 알람은 작성할 수 없습니다\n${finalDate}로 자동 변경되었습니다",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                date = finalDate
                repeatDays = emptySet()
                showCalendar = false
            },
            onDismissRequest = { showCalendar = false },
        )
    }

    val colors = MiyaTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            AlarmEditHeader(onBack = onBack)

            // 스크롤 가능한 콘텐츠 영역
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    // 아래에 떠 있는 저장 버튼만큼 자리를 비운다. 버튼은 56dp에
                    // 위아래 16dp씩, 거기에 내비게이션 바까지 얹혀 있다. 88dp만
                    // 비워 두면 그 내비게이션 바 높이만큼 마지막 카드가 가려진다.
                    .padding(bottom = 88.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SoftCard {
                    Text(text = "시간", fontWeight = FontWeight.Bold, color = colors.primary)
                    MiyaTimePicker(
                        time = time,
                        onTimeChange = { newTime -> time = newTime },
                    )
                }

                AlarmScheduleSection(
                    date = date,
                    repeatDays = repeatDays,
                    onOpenCalendar = { showCalendar = true },
                    onToggleRepeatDay = { day ->
                        val isSelected = repeatDays.contains(day)
                        repeatDays = if (isSelected) repeatDays - day else repeatDays + day
                        date = null
                    },
                )

                AlarmSoundModeToggle(
                    isVideo = isVideoMode,
                    onSelectVoice = { videoId = null },
                    onSelectVideo = {
                        // 첫 진입 시엔 아직 고른 영상이 없으므로 목록만 펼친다.
                        if (videoId == null) videoId = ""
                    },
                )

                if (isVideoMode) {
                    AlarmVideoSection(
                        packVideosMap = packVideosMap,
                        selectedVideoId = videoId?.takeIf { it.isNotBlank() },
                        preparingVideoId = preparingVideoId,
                        errorMessage = videoError,
                        lockedPacks = lockedPacks,
                        // "이미 쓰던 것"은 편집 중인 값이 아니라 저장된 값으로 정한다.
                        originalVideoId = alarm.videoId,
                        onVideoSelected = { video ->
                            videoId = video.id
                            onVideoSelected(video)
                        },
                    )
                } else {
                    AlarmVoiceSection(
                        packVoicesMap = packVoicesMap,
                        lockedPacks = lockedPacks,
                        selectedVoiceId = voiceId,
                        playingVoiceId = playingVoiceId,
                        isBuffering = isBuffering,
                        isPlaying = isPlaying,
                        onPlayToggle = onPlayToggle,
                        onOpenSelection = { showVoiceSelection = true },
                    )
                }

                AlarmMemoSection(
                    memo = title,
                    onMemoChange = { title = it },
                )

                // 기존 알람에만 삭제 버튼 표시
                if (onDelete != null && alarm.id != 0) {
                    DeleteAlarmButton(onClick = onDelete)
                }
            }
        }

        // 하단 고정 저장 버튼
        SaveAlarmButton(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .navigationBarsPadding(),
            onClick = {
                val finalDate = if (date == null && repeatDays.isEmpty()) LocalDate.now() else date

                // 반복 알람이 아닐 때만 이전 시간 체크 → 차단
                val isPast = repeatDays.isEmpty() &&
                    finalDate != null &&
                    LocalDateTime.of(finalDate, time).isBefore(LocalDateTime.now())

                when {
                    isPast -> Toast.makeText(
                        context,
                        "이전 시간 알람은 저장할 수 없습니다.\n시간을 변경해 주세요.",
                        Toast.LENGTH_SHORT,
                    ).show()
                    // 영상 모드로 두고 아무것도 고르지 않으면 무음 알람이 된다.
                    videoId == "" -> Toast.makeText(
                        context,
                        "재생할 영상을 선택해 주세요.",
                        Toast.LENGTH_SHORT,
                    ).show()
                    // 준비가 끝나기 전에 저장하면 알람 시각에 파일이 없다.
                    preparingVideoId != null -> Toast.makeText(
                        context,
                        "영상을 준비하는 중입니다. 잠시만 기다려 주세요.",
                        Toast.LENGTH_SHORT,
                    ).show()
                    // 고른 영상을 받지 못했다(대개 오프라인). 그대로 저장하면 울릴 때 영상이
                    // 없어 다른 소리로 대신 울린다. 다시 받을 때까지 저장을 막는다.
                    !videoId.isNullOrBlank() && videoError != null -> Toast.makeText(
                        context,
                        videoError,
                        Toast.LENGTH_SHORT,
                    ).show()
                    else -> onSave(
                        time,
                        voiceId,
                        title.ifEmpty { null },
                        repeatDays,
                        finalDate,
                        videoId?.takeIf { it.isNotBlank() },
                    )
                }
            },
        )

        if (showVoiceSelection) {
            VoiceSelectionPage(
                packVoicesMap = packVoicesMap,
                lockedPacks = lockedPacks,
                originalVoiceId = alarm.voiceId,
                selectedVoiceId = voiceId,
                playingVoiceId = playingVoiceId,
                isBuffering = isBuffering,
                isPlaying = isPlaying,
                onVoiceSelected = {
                    voiceId = it
                    showVoiceSelection = false
                },
                onPlayToggle = onPlayToggle,
                onClose = { showVoiceSelection = false }
            )
        }
    }
}

@Composable
private fun AlarmEditHeader(onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "뒤로가기",
                tint = colors.ink,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "알람 편집",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
            Text(
                text = "미야의 목소리로 특별한 하루를 시작해요",
                fontSize = 12.sp,
                color = colors.inkMuted,
            )
        }
        Spacer(modifier = Modifier.size(48.dp))
    }
}

private val AlarmDayOptions = listOf(
    AlarmDayOption(DayOfWeek.MONDAY, "월"),
    AlarmDayOption(DayOfWeek.TUESDAY, "화"),
    AlarmDayOption(DayOfWeek.WEDNESDAY, "수"),
    AlarmDayOption(DayOfWeek.THURSDAY, "목"),
    AlarmDayOption(DayOfWeek.FRIDAY, "금"),
    AlarmDayOption(DayOfWeek.SATURDAY, "토"),
    AlarmDayOption(DayOfWeek.SUNDAY, "일"),
)

private data class AlarmDayOption(
    val day: DayOfWeek,
    val label: String,
)

private const val ALARM_MEMO_MAX_LENGTH = 50

@Composable
private fun AlarmMemoSection(
    memo: String,
    onMemoChange: (String) -> Unit,
) {
    val colors = MiyaTheme.colors

    SoftCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "메모 (선택)", fontWeight = FontWeight.Bold, color = colors.primary)
            Text(
                text = "${memo.length}/$ALARM_MEMO_MAX_LENGTH",
                fontSize = 12.sp,
                color = colors.inkMuted,
            )
        }

        TextField(
            value = memo,
            onValueChange = { if (it.length <= ALARM_MEMO_MAX_LENGTH) onMemoChange(it) },
            maxLines = 2,
            // 예시 문장은 미야가 한 말처럼 보여서, 어디에 쓰이는지만 알린다.
            placeholder = { Text(text = "알람이 울릴 때 화면에 띄울 말", color = colors.ink.copy(alpha = 0.4f)) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun AlarmScheduleSection(
    date: LocalDate?,
    repeatDays: Set<DayOfWeek>,
    onOpenCalendar: () -> Unit,
    onToggleRepeatDay: (DayOfWeek) -> Unit,
) {
    val colors = MiyaTheme.colors

    SoftCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "반복", fontWeight = FontWeight.Bold, color = colors.primary)

            IconButton(
                onClick = onOpenCalendar,
                modifier = Modifier.size(24.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = "특정 날짜 선택",
                    tint = colors.primary.copy(alpha = 0.7f),
                )
            }
        }

        // 제목과 요일 칩이 붙어 보이지 않게 띄운다.
        Spacer(modifier = Modifier.height(12.dp))

        if (date != null) {
            Text(
                text = "선택한 날짜: ${buildAlarmScheduleSummary(date = date, repeatDays = repeatDays)}",
                fontSize = 13.sp,
                color = colors.inkMuted,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (date != null) Modifier.padding(top = 4.dp) else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AlarmDayOptions.forEach { option ->
                RepeatDayChip(
                    label = option.label,
                    selected = repeatDays.contains(option.day),
                    onClick = { onToggleRepeatDay(option.day) },
                )
            }
        }
    }
}

@Composable
private fun RepeatDayChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiyaTheme.colors

    Box(
        modifier = Modifier
            .size(40.dp)
            .background(
                color = if (selected) colors.primary else colors.inkMuted.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp),
            ).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            // primary 위에는 onPrimary를 얹는다. background를 쓰면 밝은 테마색을
            // 고른 유저에게 글자가 묻힌다 — MiyaColors.kt가 짚어 둔 그 실수다.
            color = if (selected) colors.onPrimary else colors.ink,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun AlarmVoiceSection(
    packVoicesMap: Map<VoicePack, List<VoiceAsset>>,
    lockedPacks: Map<String, Int>?,
    selectedVoiceId: String,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onPlayToggle: (String, String) -> Unit,
    onOpenSelection: () -> Unit,
) {
    val colors = MiyaTheme.colors

    val selectedPack = packVoicesMap.entries.find { (_, voices) -> voices.any { it.id == selectedVoiceId } }?.key
    val selectedVoice = packVoicesMap.values.flatten().find { it.id == selectedVoiceId }
    // 구독이 끝나 잠긴 목소리를 쓰던 알람. 그대로 두되, 잠겼다고 알리고 미리듣기는 뺀다(서버가 막는다).
    val selectedLocked = selectedPack != null && lockedPacks?.containsKey(selectedPack.id) == true

    SoftCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "알람 음성", fontWeight = FontWeight.Bold, color = colors.primary)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onOpenSelection() },
            ) {
                Text(text = "목록 보기", fontSize = 13.sp, color = colors.inkMuted)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 회색 판과 썸네일 없이 이름만 두고, 오른쪽에 미리듣기를 둔다.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenSelection() }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedVoice?.name ?: "기본 목소리",
                    color = colors.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        selectedPack == null -> "미야 기본"
                        selectedLocked -> "${selectedPack.name} · ${lockBadgeText(selectedPack.minSubMonth)}"
                        else -> selectedPack.name
                    },
                    color = if (selectedLocked) colors.primary else colors.inkMuted,
                    fontSize = 12.sp,
                )
            }
            if (selectedVoice != null && !selectedLocked) {
                VoicePlayButton(
                    isBuffering = isBuffering && playingVoiceId == selectedVoice.id,
                    isPlaying = isPlaying && playingVoiceId == selectedVoice.id,
                    onClick = { onPlayToggle(selectedVoice.id, selectedVoice.audioUrl) },
                )
            }
        }
    }
}

@Composable
private fun VoicePlayButton(
    isBuffering: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(50))
            // 흰 카드 위에서도 버튼으로 보이게 강조색을 옅게 깐다.
            .background(colors.primary.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isBuffering -> CircularProgressIndicator(
                color = colors.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            isPlaying -> Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(colors.primary, RoundedCornerShape(2.dp)),
            )
            else -> Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "미리듣기",
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SaveAlarmButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors

    Button(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Text("저장하기", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DeleteAlarmButton(onClick: () -> Unit) {
    val colors = MiyaTheme.colors

    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colors.inkMuted,
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.inkMuted.copy(alpha = 0.5f)),
        shape = MaterialTheme.shapes.medium,
    ) {
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text("알람 삭제", fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

private fun buildAlarmScheduleSummary(
    date: LocalDate?,
    repeatDays: Set<DayOfWeek>,
): String =
    when {
        date != null -> {
            date.toString()
        }

        repeatDays.isNotEmpty() -> {
            if (repeatDays.size == AlarmDayOptions.size) {
                "매일 반복"
            } else {
                repeatDays.sorted().joinToString(", ") { day ->
                    AlarmDayOptions.first { it.day == day }.label
                } + " 반복"
            }
        }

        else -> {
            "${LocalDate.now()} (오늘)"
        }
    }

@Composable
fun VoiceSelectionPage(
    packVoicesMap: Map<VoicePack, List<VoiceAsset>>,
    selectedVoiceId: String,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onVoiceSelected: (String) -> Unit,
    onPlayToggle: (String, String) -> Unit,
    onClose: () -> Unit,
    lockedPacks: Map<String, Int>? = emptyMap(),
    /** 저장된 알람이 쓰던 목소리. 잠긴 팩이어도 이것은 다시 고를 수 있다. */
    originalVoiceId: String = selectedVoiceId,
) {
    val colors = MiyaTheme.colors
    var previewVoiceId by remember { mutableStateOf(selectedVoiceId) }
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    // 처음에는 지금 고른 목소리가 든 팩을 펼쳐 둔다. 한 번에 하나만 펼친다 — 갤러리와 같다.
    var expandedPackId by remember {
        mutableStateOf(packVoicesMap.entries.firstOrNull { (_, v) -> v.any { it.id == selectedVoiceId } }?.key?.id)
    }
    val packs = packVoicesMap.entries.toList()
    // 검색어가 이름에 들어간 목소리를 가진 팩. 검색 중에는 이 팩들이 모두 펼쳐진다.
    val matchedPackIds = remember(query, packVoicesMap) { packIdsMatching(packVoicesMap, query) }
    val listState = rememberLazyListState()

    // 검색어에 걸린 첫 팩으로 옮겨 간다. 0번 줄은 기본 목소리라 1을 더한다.
    LaunchedEffect(matchedPackIds) {
        val first = packs.indexOfFirst { it.key.id in matchedPackIds }
        if (first >= 0) listState.animateScrollToItem(first + 1)
    }

    val previewName = remember(previewVoiceId, packVoicesMap) {
        if (previewVoiceId == "default_voice") {
            "기본 목소리"
        } else {
            packVoicesMap.values.flatten()
                .find { it.id == previewVoiceId }?.name ?: "기본 목소리"
        }
    }

    // 별도 Dialog/Window를 쓰지 않고 같은 화면 내에서 전환한다.
    // Dialog는 자체 상태바 처리를 갖고 있어 상단이 어둡게 보이는 문제가 있었음.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "닫기",
                    tint = colors.ink,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "알람 음성 선택",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Text(
                    text = "미야의 목소리를 선택해보세요",
                    fontSize = 12.sp,
                    color = colors.inkMuted,
                )
            }
            Spacer(modifier = Modifier.size(48.dp))
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                placeholder = { Text("목소리 이름으로 검색...", color = colors.primary.copy(alpha = 0.5f)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.primary) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.primary.copy(alpha = 0.3f),
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    cursorColor = colors.primary,
                ),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    VoiceRow(
                        name = "기본 목소리",
                        subtitle = "시스템 기본음",
                        selected = previewVoiceId == "default_voice",
                        isBuffering = false,
                        isPlaying = false,
                        onClick = { previewVoiceId = "default_voice" },
                        onPlayClick = null,
                    )
                }
                items(packs, key = { it.key.id }) { (pack, voices) ->
                    val searching = query.isNotBlank()
                    VoicePackSection(
                        pack = pack,
                        voices = voices,
                        locked = lockedPacks?.containsKey(pack.id) == true,
                        // 잠긴 팩(또는 아직 모를 때)에서는 이 알람이 원래 쓰던 목소리만 고를 수 있다.
                        canPick = { SubscriberLock.canPick(it.packId, it.id == originalVoiceId, lockedPacks) },
                        expanded = if (searching) pack.id in matchedPackIds else expandedPackId == pack.id,
                        query = query,
                        selectedVoiceId = previewVoiceId,
                        playingVoiceId = playingVoiceId,
                        isBuffering = isBuffering,
                        isPlaying = isPlaying,
                        onToggle = {
                            // 검색 중에 접으면 검색을 끝낸 것으로 보고 그 팩만 남긴다.
                            if (searching) query = ""
                            expandedPackId = if (expandedPackId == pack.id && !searching) null else pack.id
                        },
                        onSelect = { previewVoiceId = it.id },
                        onPlay = { onPlayToggle(it.id, it.audioUrl) },
                    )
                }
                if (query.isNotBlank() && matchedPackIds.isEmpty()) {
                    item {
                        Text(
                            text = "\"${query.trim()}\"와 맞는 목소리가 없어요",
                            color = colors.inkMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
                    }
                }
            }

            SoftCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = previewName, color = colors.ink, fontWeight = FontWeight.SemiBold)
                    }
                    SoftPillButton(
                        text = "선택하기",
                        onClick = {
                            onVoiceSelected(previewVoiceId)
                        },
                    )
                }
            }
        }
    }

/** 이름에 [query]가 들어간 목소리를 가진 팩의 id. 검색어가 비면 없다. */
internal fun packIdsMatching(packVoicesMap: Map<VoicePack, List<VoiceAsset>>, query: String): Set<String> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptySet()
    return packVoicesMap.filter { (_, voices) -> voices.any { it.name.contains(needle, ignoreCase = true) } }
        .keys.map { it.id }.toSet()
}

/**
 * 보이스팩 한 묶음. 접혀 있으면 이름과 목소리 개수만, 펼치면 목소리 목록이 보인다.
 * 검색 중이면 이름이 걸린 목소리를 강조색으로 칠한다.
 */
@Composable
private fun VoicePackSection(
    pack: VoicePack,
    voices: List<VoiceAsset>,
    /** 잠긴 팩이면 자물쇠와 "구독 N개월부터"를 달고, 미리 듣지 못한다. */
    locked: Boolean,
    /** 이 목소리를 고를 수 있는지. 잠긴 팩에서는 알람이 원래 쓰던 것만 된다. */
    canPick: (VoiceAsset) -> Boolean,
    expanded: Boolean,
    query: String,
    selectedVoiceId: String,
    playingVoiceId: String?,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    onSelect: (VoiceAsset) -> Unit,
    onPlay: (VoiceAsset) -> Unit,
) {
    val colors = MiyaTheme.colors
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "voicePackArrow")
    val hasSelected = voices.any { it.id == selectedVoiceId }

    SoftCard(contentPadding = 0.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = pack.name, color = colors.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    // 접혀 있어도 이 팩의 목소리를 골라 둔 것은 알 수 있게 한다.
                    text = buildString {
                        append(if (locked) lockBadgeText(pack.minSubMonth) else "목소리 ${voices.size}개")
                        if (hasSelected) append(" · 선택됨")
                    },
                    color = if (hasSelected || locked) colors.primary else colors.inkMuted,
                    fontSize = 12.sp,
                )
            }
            if (locked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "잠김",
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
            }
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "접기" else "펼치기",
                tint = colors.inkMuted,
                modifier = Modifier.size(24.dp).rotate(arrowRotation),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HorizontalDivider(
                    color = colors.ink.copy(alpha = 0.06f),
                    modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 4.dp),
                )
                voices.forEach { voice ->
                    val matched = query.isNotBlank() && voice.name.contains(query.trim(), ignoreCase = true)
                    val enabled = canPick(voice)
                    VoiceRow(
                        name = voice.name,
                        subtitle = null,
                        selected = selectedVoiceId == voice.id,
                        highlighted = matched,
                        isBuffering = isBuffering && playingVoiceId == voice.id,
                        isPlaying = isPlaying && playingVoiceId == voice.id,
                        enabled = enabled,
                        onClick = { onSelect(voice) },
                        // 잠긴 목소리는 서버가 파일을 막아 미리 듣지 못한다.
                        onPlayClick = if (locked) null else ({ onPlay(voice) }),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceRow(
    name: String,
    subtitle: String?,
    selected: Boolean,
    isBuffering: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayClick: (() -> Unit)?,
    highlighted: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.surfaceMuted else colors.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = when {
                    highlighted -> colors.primary
                    enabled -> colors.ink
                    else -> colors.inkMuted
                },
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 14.sp,
            )
            if (subtitle != null) Text(text = subtitle, color = colors.inkMuted, fontSize = 12.sp)
        }
        if (onPlayClick != null) {
            VoicePlayButton(
                isBuffering = isBuffering,
                isPlaying = isPlaying,
                onClick = onPlayClick,
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.size(8.dp))
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "선택됨",
                tint = colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// =================================================================
// 프리뷰
//
// 화면 전체보다 조각 단위 프리뷰가 손보기 편하다. 상태를 갈아 끼워 가며
// 봐야 하는 것들은 상태별로 따로 두었다.
// =================================================================

private val previewTheme = VoicePack(id = "t1", name = "기본 보이스팩")

private val previewVoices = listOf(
    VoiceAsset(id = "v1", packId = "t1", name = "기본 목소리", audioUrl = ""),
    VoiceAsset(id = "v2", packId = "t1", name = "상냥한 아침", audioUrl = "", isDownloaded = true),
)

@Preview(showBackground = true, name = "헤더")
@Composable
private fun AlarmEditHeaderPreview() {
    MiyaTheme { AlarmEditHeader(onBack = {}) }
}

@Preview(showBackground = true, name = "시간 휠")
@Composable
private fun MiyaTimePickerPreview() {
    MiyaTheme {
        Box(modifier = Modifier.background(MiyaTheme.colors.surface)) {
            MiyaTimePicker(time = LocalTime.of(7, 30), onTimeChange = {})
        }
    }
}

@Preview(showBackground = true, name = "휠 하나", widthDp = 120)
@Composable
private fun CustomWheelPickerPreview() {
    MiyaTheme {
        CustomWheelPicker(
            items = (1..12).map { String.format("%02d", it) },
            initialIndex = 6,
            onItemSelected = {},
        )
    }
}

@Preview(showBackground = true, name = "반복 — 요일 선택")
@Composable
private fun AlarmScheduleSectionPreview() {
    MiyaTheme {
        AlarmScheduleSection(
            date = null,
            repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            onOpenCalendar = {},
            onToggleRepeatDay = {},
        )
    }
}

@Preview(showBackground = true, name = "반복 — 특정 날짜")
@Composable
private fun AlarmScheduleSectionDatePreview() {
    MiyaTheme {
        AlarmScheduleSection(
            date = LocalDate.of(2026, 8, 15),
            repeatDays = emptySet(),
            onOpenCalendar = {},
            onToggleRepeatDay = {},
        )
    }
}

@Preview(showBackground = true, name = "요일 칩")
@Composable
private fun RepeatDayChipPreview() {
    MiyaTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RepeatDayChip("월", selected = true, onClick = {})
            RepeatDayChip("화", selected = false, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "메모 — 비어 있음")
@Composable
private fun AlarmMemoSectionEmptyPreview() {
    MiyaTheme { AlarmMemoSection(memo = "", onMemoChange = {}) }
}

@Preview(showBackground = true, name = "메모 — 입력됨")
@Composable
private fun AlarmMemoSectionFilledPreview() {
    MiyaTheme { AlarmMemoSection(memo = "오늘도 잘할 수 있어, 화이팅!", onMemoChange = {}) }
}

@Preview(showBackground = true, name = "목소리 구역")
@Composable
private fun AlarmVoiceSectionPreview() {
    MiyaTheme {
        AlarmVoiceSection(
            packVoicesMap = mapOf(previewTheme to previewVoices),
            lockedPacks = emptyMap(),
            selectedVoiceId = "v1",
            playingVoiceId = null,
            isBuffering = false,
            isPlaying = false,
            onPlayToggle = { _, _ -> },
            onOpenSelection = {},
        )
    }
}

@Preview(showBackground = true, name = "재생 버튼 — 세 상태")
@Composable
private fun VoicePlayButtonPreview() {
    MiyaTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VoicePlayButton(isBuffering = false, isPlaying = false, onClick = {})
            VoicePlayButton(isBuffering = false, isPlaying = true, onClick = {})
            VoicePlayButton(isBuffering = true, isPlaying = false, onClick = {})
        }
    }
}

@Preview(showBackground = true, name = "목소리 한 줄")
@Composable
private fun VoiceRowPreview() {
    MiyaTheme {
        Column {
            VoiceRow(
                name = "기본 목소리",
                subtitle = "미야 기본",
                selected = true,
                isBuffering = false,
                isPlaying = false,
                onClick = {},
                onPlayClick = {},
            )
            VoiceRow(
                name = "상냥한 아침",
                subtitle = "이벤트 보이스팩",
                selected = false,
                isBuffering = false,
                isPlaying = false,
                onClick = {},
                onPlayClick = null,
            )
        }
    }
}

@Preview(showBackground = true, name = "목소리 고르기 화면", heightDp = 640)
@Composable
private fun VoiceSelectionPagePreview() {
    MiyaTheme {
        VoiceSelectionPage(
            packVoicesMap = mapOf(previewTheme to previewVoices),
            selectedVoiceId = "v1",
            playingVoiceId = null,
            isBuffering = false,
            isPlaying = false,
            onVoiceSelected = {},
            onPlayToggle = { _, _ -> },
            onClose = {},
        )
    }
}

@Preview(showBackground = true, name = "저장 버튼")
@Composable
private fun SaveAlarmButtonPreview() {
    MiyaTheme { SaveAlarmButton(onClick = {}, modifier = Modifier.fillMaxWidth()) }
}

@Preview(showBackground = true, name = "삭제 버튼")
@Composable
private fun DeleteAlarmButtonPreview() {
    MiyaTheme { DeleteAlarmButton(onClick = {}) }
}

@Preview(showBackground = true, name = "달력 요일 머리글")
@Composable
private fun MonthHeaderPreview() {
    MiyaTheme { MonthHeader(daysOfWeek = DayOfWeek.entries.toList()) }
}

@Preview(showBackground = true, name = "2. Edit Page - Dark Mode")
@Composable
fun AlarmEditPageDarkPreview() {
    val mockAlarm = MiyaAlarm(
        id = 1,
        time = LocalTime.of(7, 30),
        voiceId = "energetic_start",
        title = "Wake Up!",
        repeatDays = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        ),
        date = null,
        isEnabled = true,
    )

    MiyaTheme {
        Box(modifier = Modifier.background(MiyaTheme.colors.background)) {
            AlarmEditPage(
                alarm = mockAlarm,
                packVoicesMap = emptyMap(),
                playingVoiceId = null,
                isBuffering = false,
                isPlaying = false,
                onSave = { _, _, _, _, _, _ -> },
                onPlayToggle = { _, _ -> }
            )
        }
    }
}
