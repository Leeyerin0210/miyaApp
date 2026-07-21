package com.nemuria.miya.ui.alarm

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.home.HomeDefaults
import com.nemuria.miya.util.AlarmScheduler
import com.nemuria.miya.util.BroadcastAlarmScheduler
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/** 알람 탭 상단의 방송 알림 카드에 표시할 다음 방송 요약. */
data class NextBroadcastAlarmUi(
    val dayText: String, // "오늘" / "내일" / "7.21 (화)"
    val timeText: String, // "오후 8:00"
    val countdownText: String, // "2시간 34분 후"
    val category: String?,
)

data class ThemeVoicesUi(
    val theme: Theme,
    val voices: List<VoiceAsset>,
)

@HiltViewModel
class AlarmViewModel @Inject constructor(
    private val repository: AlarmRepository,
    private val voiceRepository: VoiceRepository,
    private val themeRepository: ThemeRepository,
    private val scheduler: AlarmScheduler,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
    private val dateTimeProvider: DateTimeProvider,
) : ViewModel() {

    val broadcastAlarmEnabled: StateFlow<Boolean> = broadcastSettingsRepository.getSettings()
        .map { it.enabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val nextBroadcast: StateFlow<NextBroadcastAlarmUi?> = scheduleRepository.getAllSchedules()
        .map { schedules ->
            val now = dateTimeProvider.nowLDT()
            val next = HomeDefaults.selectNextBroadcast(schedules, now) ?: return@map null
            val startTime = next.startTime ?: return@map null
            val target = LocalDateTime.of(next.date, startTime)
            val hour12 = if (startTime.hour % 12 == 0) 12 else startTime.hour % 12
            val ampm = if (startTime.hour < 12) "오전" else "오후"
            NextBroadcastAlarmUi(
                dayText = when (next.date) {
                    now.toLocalDate() -> "오늘"
                    now.toLocalDate().plusDays(1) -> "내일"
                    else -> "${next.date.monthValue}.${next.date.dayOfMonth} (${next.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)})"
                },
                timeText = "$ampm $hour12:${"%02d".format(startTime.minute)}",
                countdownText = formatCountdown(target, now),
                category = next.category,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 방해 금지 시간대가 하나라도 켜져 있으면 "설정됨". */
    val dndSummaryText: StateFlow<String> = broadcastSettingsRepository.getDndWindows()
        .map { windows -> if (windows.any { it.enabled }) "설정됨" else "설정 안 함" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "설정 안 함")

    fun toggleBroadcastAlarm() {
        viewModelScope.launch {
            broadcastSettingsRepository.setEnabled(!broadcastAlarmEnabled.value)
            broadcastAlarmScheduler.sync()
        }
    }

    private fun formatCountdown(target: LocalDateTime, now: LocalDateTime): String {
        val totalMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(0)
        val days = totalMinutes / (24 * 60)
        if (days > 0) return "${days}일 후"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (hours > 0) "${hours}시간 ${mins}분 후" else "${mins}분 후"
    }

    val alarms: StateFlow<List<MiyaAlarm>> = repository.getAllAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _editingAlarm = MutableStateFlow<MiyaAlarm?>(null)
    val editingAlarm: StateFlow<MiyaAlarm?> = _editingAlarm.asStateFlow()

    /** 이전 시간 알람이 다음 날로 자동 변경되었을 때 발행 */
    private val _pastTimeEvent = MutableSharedFlow<Unit>()
    val pastTimeEvent: SharedFlow<Unit> = _pastTimeEvent.asSharedFlow()

    /** 개방된 모든 테마의 목소리를 테마별로 그룹핑한 맵. */
    val themeVoicesMap: StateFlow<Map<Theme, List<VoiceAsset>>> = combine(
        themeRepository.getUnlockedThemes(),
        voiceRepository.getAllVoices()
    ) { themes, voices ->
        // 미다운로드 보이스 자동 다운로드
        val unlockedThemeIds = themes.map { it.id }.toSet()
        voices.filter { it.themeId in unlockedThemeIds && !it.isDownloaded }.forEach { voice ->
            viewModelScope.launch {
                kotlin.runCatching { voiceRepository.downloadAndStoreVoice(voice) }
            }
        }
        themes.associateWith { theme -> voices.filter { it.themeId == theme.id } }
            .filterValues { it.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** 갤러리에 노출되는 모든 테마(잠긴 테마 포함) 기준으로 그룹핑한 목소리. "테마별 보기" 탭용. */
    val allThemeVoices: StateFlow<List<ThemeVoicesUi>> = combine(
        themeRepository.getVisibleThemesWithState(),
        voiceRepository.getAllVoices(),
    ) { themes, voices ->
        themes
            .map { theme -> ThemeVoicesUi(theme, voices.filter { it.themeId == theme.id }) }
            .filter { it.voices.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var mediaPlayer: MediaPlayer? = null
    private val _currentlyPlayingId = MutableStateFlow<String?>(null)
    val currentlyPlayingId: StateFlow<String?> = _currentlyPlayingId.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    init {
        mediaPlayer = MediaPlayer().apply {
            setOnPreparedListener {
                _isBuffering.value = false
                _isPlaying.value = true
                start()
            }
            setOnCompletionListener {
                _currentlyPlayingId.value = null
                _isPlaying.value = false
                _isBuffering.value = false
            }
            setOnErrorListener { _, _, _ ->
                _currentlyPlayingId.value = null
                _isPlaying.value = false
                _isBuffering.value = false
                true
            }
        }
    }

    fun startEditing(alarm: MiyaAlarm?) {
        _editingAlarm.value = alarm ?: MiyaAlarm(id = 0)
    }

    fun stopEditing() {
        stopVoice()
        _editingAlarm.value = null
    }

    // --- Audio Player ---
    fun playVoice(assetId: String, audioUrl: String) {
        if (_currentlyPlayingId.value == assetId && (_isPlaying.value || _isBuffering.value)) {
            stopVoice()
            return
        }
        stopVoice()
        if (audioUrl.isBlank()) return

        _currentlyPlayingId.value = assetId
        _isBuffering.value = true
        _isPlaying.value = false
        try {
            mediaPlayer?.apply {
                reset()
                setDataSource(audioUrl)
                prepareAsync()
            }
        } catch (e: Exception) {
            _currentlyPlayingId.value = null
            _isBuffering.value = false
        }
    }

    fun stopVoice() {
        if (mediaPlayer?.isPlaying == true) {
            mediaPlayer?.pause()
        }
        mediaPlayer?.reset()
        _currentlyPlayingId.value = null
        _isPlaying.value = false
        _isBuffering.value = false
    }

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    fun saveAlarm(
        time: LocalTime,
        voiceId: String,
        title: String?,
        repeatDays: Set<DayOfWeek>,
        date: LocalDate?,
    ) {
        val current = _editingAlarm.value ?: return
        viewModelScope.launch {
            val alarmToSave = current.copy(
                time = time,
                voiceId = voiceId,
                title = title,
                repeatDays = repeatDays,
                date = date,
                isEnabled = true,
            )
            if (alarmToSave.id == 0) {
                val newId = repository.insertAlarm(alarmToSave)
                scheduler.schedule(alarmToSave.copy(id = newId))

            } else {
                repository.updateAlarm(alarmToSave)
                scheduler.schedule(alarmToSave)
            }
            stopEditing()
        }
    }

    fun toggleAlarm(alarm: MiyaAlarm) {
        val updated = alarm.copy(isEnabled = !alarm.isEnabled)
        viewModelScope.launch {
            repository.updateAlarm(updated)
            if (updated.isEnabled) {
                scheduler.schedule(updated)
            } else {
                scheduler.cancel(updated)
            }
        }
    }

    fun deleteAlarm(alarm: MiyaAlarm) {
        viewModelScope.launch {
            repository.deleteAlarm(alarm)
            scheduler.cancel(alarm)
            if (_editingAlarm.value?.id == alarm.id) {
                stopEditing()
            }
        }
    }

}
