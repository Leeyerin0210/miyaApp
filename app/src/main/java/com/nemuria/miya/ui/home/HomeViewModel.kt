package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.local.DateAnchorStore
import com.nemuria.miya.data.repository.ChzzkLoginRepository
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.domain.model.DDay
import com.nemuria.miya.domain.model.DateSource
import com.nemuria.miya.domain.model.daysSince
import com.nemuria.miya.domain.model.parseFollowDate
import com.nemuria.miya.domain.model.resolveAnchor
import com.nemuria.miya.domain.model.shouldOfferFollow
import com.nemuria.miya.domain.model.LiveBadge
import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.DDayRepository
import com.nemuria.miya.domain.repository.LiveStatusRepository
import com.nemuria.miya.domain.repository.NoticeRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import com.nemuria.miya.ui.notice.formatNoticeDate
import com.nemuria.miya.ui.theme.ThemeManager
import com.nemuria.miya.util.BroadcastAlarmScheduler
import com.nemuria.miya.util.DDayCalculator
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    val imageUrl: String?,
)

/** 홈 카드가 쓰는 것만. 본문은 공지 화면에서 읽는다. */
data class HomeNoticeUi(
    val title: String,
    val dateText: String,
)

data class HomeUiState(
    val mainImageUrl: String? = null,
    val daysSinceMeeting: Long = 1,
    val meetingStartText: String = "",
    /** 함께한 날의 출처. 날짜 줄 옆 표시가 이걸 따른다. */
    val dateSource: DateSource = DateSource.FIRST_RUN,
    /** 로그인했고 팔로우 날짜를 알 때만 true. 시트의 "팔로우 날짜 쓰기"가 이걸 본다. */
    val canUseFollow: Boolean = false,
    /** 팔로우 날짜로 바꿀지 물을 때의 날짜 글자("yyyy.MM.dd"). 묻지 않을 때는 null. */
    val followOfferDateText: String? = null,
    val nextBroadcast: NextBroadcastUi? = null,
    val broadcastAlarmEnabled: Boolean = false,
    val ddays: List<HomeDDayUi> = emptyList(),
    /** 가장 위에 오는 공지. 하나도 없으면 null. */
    val latestNotice: HomeNoticeUi? = null,
    /** 서버가 방송 중이라고 적었고 그 기록이 신선할 때만 true. [HomeViewModel.isLive]를 화면이 채워 넣는다. */
    val isLive: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
    private val ddayRepository: DDayRepository,
    private val noticeRepository: NoticeRepository,
    private val liveStatusRepository: LiveStatusRepository,
    private val dateAnchorStore: DateAnchorStore,
    private val chzzkLoginRepository: ChzzkLoginRepository,
    private val entitlementRepository: EntitlementRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    /**
     * LIVE 배지. 1분 틱으로 신선도를 다시 따져, 서버가 멈추면 배지도 꺼진다.
     *
     * 다른 상태와 달리 화면이 보일 때만 돈다. 서버가 `liveStatus/miya`를 1분마다
     * 고쳐 쓰므로, 앱이 뒤로 가 있는 동안에도 리스너를 붙여 두면 유저 한 명이
     * 하루 최대 1,440번을 읽는다. 화면이 구독을 끊고 5초가 지나면 리스너와
     * 틱을 함께 내리고, 다시 보이면 최신 문서를 한 번 읽고 이어 간다.
     */
    val isLive: StateFlow<Boolean> = combine(
        liveStatusRepository.observe(),
        flow {
            while (true) {
                emit(dateTimeProvider.nowMillis())
                delay(LIVE_TICK_MILLIS)
            }
        },
    ) { snapshot, now -> LiveBadge.isLive(snapshot, now) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(LIVE_STOP_TIMEOUT_MILLIS), false)

    // init보다 먼저 만들어져야 한다(init의 launch가 바로 읽는다).
    private val anchorPrefs = MutableStateFlow(readAnchorPrefs())

    init {
        // 적용 테마의 메인 이미지 반영
        viewModelScope.launch {
            themeManager.currentMainImageUrl.collectLatest { url ->
                _uiState.update { it.copy(mainImageUrl = url) }
            }
        }

        // 함께한 날: 기기에 저장한 설정과 치지직 팔로우 날짜로 기준일을 정한다.
        val firstRun = dateAnchorStore.firstRunDate
        viewModelScope.launch {
            combine(anchorPrefs, followDate()) { prefs, follow ->
                val today = dateTimeProvider.nowLocalDate()
                val anchor = resolveAnchor(firstRun, prefs.custom, prefs.useFollow, follow)
                val offer = shouldOfferFollow(prefs.custom, prefs.useFollow, follow, prefs.offerAsked)
                _uiState.update {
                    it.copy(
                        daysSinceMeeting = daysSince(anchor.date, today),
                        meetingStartText = anchor.date.format(DATE_FORMAT),
                        dateSource = anchor.source,
                        canUseFollow = follow != null,
                        followOfferDateText = if (offer) follow?.format(DATE_FORMAT) else null,
                    )
                }
            }.collect { }
        }

        // D-DAY 카드 목록 (Firestore ddays 컬렉션)
        viewModelScope.launch {
            ddayRepository.getDDays().collectLatest { ddays ->
                val now = dateTimeProvider.nowLocalDate()
                _uiState.update { it.copy(ddays = ddays.mapNotNull { d -> d.toUi(now) }) }
            }
        }

        // 홈 카드에 걸 공지. 저장소가 이미 고정 먼저·최신순으로 정렬해 준다.
        viewModelScope.launch {
            noticeRepository.getNotices().collectLatest { notices ->
                _uiState.update { state ->
                    state.copy(
                        latestNotice = notices.firstOrNull()?.let { notice ->
                            HomeNoticeUi(
                                title = notice.title,
                                dateText = formatNoticeDate(notice.createdAt),
                            )
                        },
                    )
                }
            }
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

    private data class AnchorPrefs(
        val custom: LocalDate?,
        val useFollow: Boolean,
        val offerAsked: Boolean,
    )

    private fun readAnchorPrefs() = AnchorPrefs(
        custom = dateAnchorStore.customDate,
        useFollow = dateAnchorStore.useFollow,
        offerAsked = dateAnchorStore.followOfferAsked,
    )

    /** 로그인했고 서버가 팔로우 날짜를 알 때만 값이 있다. 로그아웃하면 null로 돌아가 첫 실행일로 되돌아간다. */
    private fun followDate() = combine(
        entitlementRepository.entitlement,
        chzzkLoginRepository.observeMember(),
    ) { entitlement, member ->
        if (entitlement.signedIn) parseFollowDate(member?.followDate) else null
    }

    /** "팔로우 날짜로 바꿀까요?"에 대한 답. 어느 쪽이든 다시 묻지 않는다. */
    fun answerFollowOffer(accept: Boolean) {
        dateAnchorStore.followOfferAsked = true
        if (accept) dateAnchorStore.useFollow = true
        anchorPrefs.value = readAnchorPrefs()
    }

    /** 시트의 "팔로우 날짜 쓰기". 직접 고른 날짜는 지운다(방금 한 선택이 이긴다). */
    fun useFollowDate() {
        dateAnchorStore.customDate = null
        dateAnchorStore.useFollow = true
        anchorPrefs.value = readAnchorPrefs()
    }

    /** 시트의 "날짜 직접 고르기". 미래 날짜는 받지 않는다. */
    fun pickCustomDate(date: LocalDate) {
        if (date.isAfter(dateTimeProvider.nowLocalDate())) return
        dateAnchorStore.customDate = date
        anchorPrefs.value = readAnchorPrefs()
    }

    /** 다음 방송 카드의 알림 버튼 = 방송 알림 전역 토글. */
    fun toggleBroadcastAlarm() {
        viewModelScope.launch {
            broadcastSettingsRepository.setEnabled(!_uiState.value.broadcastAlarmEnabled)
            broadcastAlarmScheduler.sync()
        }
    }

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd")
        const val LIVE_TICK_MILLIS = 60_000L

        /** 화면이 잠깐 가려지는 정도(회전, 짧은 전환)로는 리스너를 다시 붙이지 않게 둔다. */
        const val LIVE_STOP_TIMEOUT_MILLIS = 5_000L
    }

    private fun DDay.toUi(today: LocalDate): HomeDDayUi? {
        // 표시 날짜와 남은 날짜가 같은 값에서 나와야 한다. 예전에는 남은 날짜만
        // 다음 발생일로 계산하고 날짜는 저장된 값을 그대로 써서, 매년 반복 일정이
        // "2026.02.10 D-198"처럼 지난 날짜에 미래 카운트를 달고 있었다.
        val occurrence = DDayCalculator.nextOccurrence(date, repeatsYearly, today)
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, occurrence)
        if (daysLeft < 0) return null // 지난 일회성 이벤트는 숨김
        val n = DDayCalculator.occurrenceNumber(occurrence, baseYear, repeatsYearly)
        return HomeDDayUi(
            emoji = emoji,
            title = DDayCalculator.applyOccurrenceToken(title, n),
            dateText = "${occurrence.format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))} (${occurrence.dayOfWeek.koreanShort()})",
            daysLeft = daysLeft,
            imageUrl = imageUrl,
        )
    }

    private fun StreamSchedule.toUi(today: LocalDate): NextBroadcastUi? {
        val time = startTime ?: return null
        val dayText = when (date) {
            today -> "오늘"
            today.plusDays(1) -> "내일"
            else -> "${date.monthValue}.${date.dayOfMonth} (${date.dayOfWeek.koreanShort()})"
        }
        val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        val ampm = if (time.hour < 12) "오전" else "오후"
        return NextBroadcastUi(
            dayText = dayText,
            timeText = "$ampm $hour12:${"%02d".format(time.minute)}",
            title = title,
        )
    }

    private fun java.time.DayOfWeek.koreanShort(): String =
        getDisplayName(TextStyle.SHORT, Locale.KOREAN)
}
