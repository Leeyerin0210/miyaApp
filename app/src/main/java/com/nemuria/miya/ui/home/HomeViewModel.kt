package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import com.nemuria.miya.ui.theme.ThemeManager
import com.nemuria.miya.util.BroadcastAlarmScheduler
import com.nemuria.miya.util.DDayCalculator
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class NextBroadcastUi(
    val dayText: String, // "오늘" / "내일" / "7.21 (화)"
    val timeText: String, // "오후 8:00"
    val title: String,
)

data class HomeDDayUi(
    val emoji: String,
    val title: String,
    val dateText: String, // "2025.08.15 (금)"
    val daysLeft: Long,
    val imageRes: Int,
)

data class HomeUiState(
    val mainImageUrl: String? = null,
    val daysSinceMeeting: Long = 0,
    val meetingStartText: String = "",
    val quote: String = "",
    val nextBroadcast: NextBroadcastUi? = null,
    val broadcastAlarmEnabled: Boolean = false,
    val ddays: List<HomeDDayUi> = emptyList(),
    val vtuberName: String = "Miya",
    val tagline: String = HomeDefaults.TAGLINE,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    init {
        // 적용 테마의 메인 이미지 반영
        viewModelScope.launch {
            themeManager.currentMainImageUrl.collectLatest { url ->
                _uiState.update { it.copy(mainImageUrl = url) }
            }
        }

        // 함께한 날 / 한마디 / D-DAY (로컬 고정값, 추후 서버 연동)
        val today: LocalDate = dateTimeProvider.nowLocalDate()
        _uiState.update {
            it.copy(
                daysSinceMeeting = DDayCalculator.getDaysSince(HomeDefaults.MEETING_START_DATE, today),
                meetingStartText = HomeDefaults.MEETING_START_DATE.format(DateTimeFormatter.ofPattern("yyyy.MM.dd")),
                quote = HomeDefaults.quoteFor(today),
                ddays = HomeDefaults.DDAYS.mapNotNull { dday -> dday.toUi(today) },
            )
        }

        // 다음 방송 + 방송 알림 전역 설정
        viewModelScope.launch {
            combine(
                scheduleRepository.getAllSchedules(),
                broadcastSettingsRepository.getSettings(),
            ) { schedules, settings ->
                val next = HomeDefaults.selectNextBroadcast(schedules, dateTimeProvider.nowLDT())
                Pair(next, settings.enabled)
            }.collectLatest { (next, enabled) ->
                _uiState.update {
                    it.copy(
                        nextBroadcast = next?.toUi(dateTimeProvider.nowLocalDate()),
                        broadcastAlarmEnabled = enabled,
                    )
                }
            }
        }

        // 편성표 최신화 (실패해도 로컬 캐시로 표시)
        viewModelScope.launch {
            runCatching { scheduleRepository.refreshSchedules() }
        }
    }

    /** 다음 방송 카드의 알림 버튼 = 방송 알림 전역 토글. */
    fun toggleBroadcastAlarm() {
        viewModelScope.launch {
            broadcastSettingsRepository.setEnabled(!_uiState.value.broadcastAlarmEnabled)
            broadcastAlarmScheduler.sync()
        }
    }

    private fun HomeDDay.toUi(today: LocalDate): HomeDDayUi? {
        val daysLeft = if (repeatsYearly) {
            DDayCalculator.getDaysUntil(date, today)
        } else {
            java.time.temporal.ChronoUnit.DAYS.between(today, date)
        }
        if (daysLeft < 0) return null // 지난 일회성 이벤트는 숨김
        return HomeDDayUi(
            emoji = emoji,
            title = title,
            dateText = "${date.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))} (${date.dayOfWeek.koreanShort()})",
            daysLeft = daysLeft,
            imageRes = imageRes,
        )
    }

    private fun StreamSchedule.toUi(today: LocalDate): NextBroadcastUi {
        val dayText = when (date) {
            today -> "오늘"
            today.plusDays(1) -> "내일"
            else -> "${date.monthValue}.${date.dayOfMonth} (${date.dayOfWeek.koreanShort()})"
        }
        val hour12 = if (startTime.hour % 12 == 0) 12 else startTime.hour % 12
        val ampm = if (startTime.hour < 12) "오전" else "오후"
        return NextBroadcastUi(
            dayText = dayText,
            timeText = "$ampm $hour12:${"%02d".format(startTime.minute)}",
            title = title,
        )
    }

    private fun java.time.DayOfWeek.koreanShort(): String =
        getDisplayName(TextStyle.SHORT, Locale.KOREAN)
}
