package com.nemuria.miya.ui.alarm

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.FirebaseSession
import com.nemuria.miya.data.repository.LockedPacks
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.model.AlarmTimes
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.VideoAsset
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import com.nemuria.miya.domain.repository.VoicePackRepository
import com.nemuria.miya.domain.repository.VideoRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.home.HomeDefaults
import com.nemuria.miya.util.AlarmScheduler
import com.nemuria.miya.util.BroadcastAlarmScheduler
import com.nemuria.miya.util.AlarmVoiceFetcher
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

@HiltViewModel
class AlarmViewModel @Inject constructor(
    private val repository: AlarmRepository,
    private val voiceRepository: VoiceRepository,
    private val videoRepository: VideoRepository,
    private val voicePackRepository: VoicePackRepository,
    private val scheduler: AlarmScheduler,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val scheduleRepository: ScheduleRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
    private val dateTimeProvider: DateTimeProvider,
    private val alarmVoiceFetcher: AlarmVoiceFetcher,
    private val session: FirebaseSession,
    packLocks: LockedPacks,
    @ApplicationContext private val context: Context,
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

    /**
     * 화면에 한 번 띄우고 사라질 안내 문구.
     *
     * 예전에는 "다음 날로 자동 변경" 한 가지 경우만 있었는데 그 동작이 없어지면서
     * 아무도 발행하지 않는 신호로 남았다. 문구를 실어 보내 쓰임을 되살린다.
     */
    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    /**
     * 보이스팩별로 묶은 목소리.
     *
     * 예전에는 "보유한 음성"과 "테마별 보기"가 서로 다른 목록을 봤다 — 전자는
     * 개방한 테마만, 후자는 잠긴 테마까지. 개방이 없어진 뒤로 두 목록이 같아져서
     * 하나로 합쳤다. 목소리는 이제 테마가 아니라 보이스팩에 묶인다.
     */
    val packVoicesMap: StateFlow<Map<VoicePack, List<VoiceAsset>>> = combine(
        voicePackRepository.getVisiblePacks(),
        voiceRepository.getAllVoices(),
        packLocks.lockedPacks,
    ) { packs, voices, locked ->
        // 미다운로드 보이스 자동 다운로드. 갤러리에 보이는 팩의 것만 받는다 —
        // 목소리 목록은 컬렉션 전체라 작업 중(draft) 팩의 목소리도 섞여 있고,
        // 걸러내지 않으면 미야가 아직 올리고 있는 파일을 모든 유저가 받아 간다.
        // 잠긴 팩도 받지 않는다(서버가 막는다). 구독해 열리면 이 흐름이 다시 돌아 받는다.
        val openPackIds = packs.map { it.id }.filterNot { it in locked }.toSet()
        voices.filter { it.packId in openPackIds && !it.isDownloaded }.forEach { voice ->
            viewModelScope.launch {
                kotlin.runCatching { voiceRepository.downloadAndStoreVoice(voice) }
            }
        }
        packs.associateWith { pack -> voices.filter { it.packId == pack.id } }
            .filterValues { it.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * 지금 잠긴 보이스팩(팩 id → 구독 개월수). 알람 편집에서 이 팩의 목소리·영상은 새로 고를 수 없다.
     * 이미 그것을 쓰는 알람은 그대로 둔다(울릴 때 대신 울리는 것은 알람 서비스가 맡는다).
     * 아직 모르면 null — 그동안은 새로 고르지 못한다(SubscriberLock.canPick).
     */
    val lockedPacks: StateFlow<Map<String, Int>?> = packLocks.lockedPacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 보이스팩별 영상 목록. 목소리와 달리 용량이 커서 미리 받지 않는다. */
    val packVideosMap: StateFlow<Map<VoicePack, List<VideoAsset>>> = combine(
        voicePackRepository.getVisiblePacks(),
        videoRepository.getAllVideos(),
    ) { packs, videos ->
        packs.associateWith { pack -> videos.filter { it.packId == pack.id } }
            .filterValues { it.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** 영상 준비(다운로드+암호화) 중인 영상 id. null이면 진행 중인 작업 없음. */
    private val _preparingVideoId = MutableStateFlow<String?>(null)
    val preparingVideoId: StateFlow<String?> = _preparingVideoId.asStateFlow()

    private val _videoError = MutableStateFlow<String?>(null)
    val videoError: StateFlow<String?> = _videoError.asStateFlow()

    /**
     * 영상을 미리 받아 암호화해 둔다.
     *
     * 알람이 울리는 순간에 받으면 네트워크가 없거나 느릴 때 알람이 실패하므로,
     * 저장 전에 반드시 끝내야 한다. 성공하면 true.
     */
    suspend fun prepareVideo(video: VideoAsset): Boolean {
        // 앞서 다른 영상을 못 받은 안내가 남아 있으면 저장이 막힌다. 먼저 지운다.
        _videoError.value = null
        if (videoRepository.isDownloaded(video.id)) return true
        _preparingVideoId.value = video.id
        val result = videoRepository.downloadAndStoreVideo(video)
        _preparingVideoId.value = null
        // 길이·크기 제한은 우리 문구가 있다. 그 밖의 실패(대개 연결 문제)는 SDK가 영어
        // 문장을 주므로 그대로 보여 주지 않는다.
        result.onFailure {
            _videoError.value = if (it is IllegalArgumentException) {
                it.message ?: VIDEO_FAILED_MESSAGE
            } else {
                VIDEO_FAILED_MESSAGE
            }
        }
        return result.isSuccess
    }

    fun clearVideoError() { _videoError.value = null }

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
                // 받아 두지 않은 목소리는 서버에서 바로 튼다. 오프라인이면 여기로 온다.
                viewModelScope.launch { _message.emit(VOICE_LOAD_FAILED_MESSAGE) }
                true
            }
        }
    }

    /**
     * @param voiceId 지정하면 그 목소리가 선택된 채로 편집을 시작한다.
     *   갤러리에서 목소리를 미리듣고 바로 알람을 만드는 경로에서 쓴다.
     *   한 알람은 목소리 또는 영상 하나만 가지므로 영상 선택은 비운다.
     */
    fun startEditing(alarm: MiyaAlarm?, voiceId: String? = null) {
        val base = alarm ?: MiyaAlarm(id = 0)
        _editingAlarm.value =
            if (voiceId != null) base.copy(voiceId = voiceId, videoId = null) else base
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
        // 토큰 없는 Storage URL이라 세션 토큰을 헤더로 붙여야 열린다([FirebaseSession.storageHeaders]).
        playJob = viewModelScope.launch {
            // 받아 둔 목소리는 기기에서 바로 튼다. 오프라인에서도 들린다.
            val local = voiceRepository.getVoiceBytes(assetId)
            val headers = if (local == null) session.storageHeaders(audioUrl) else emptyMap()
            try {
                mediaPlayer?.apply {
                    reset()
                    if (local != null) {
                        setDataSource(ByteArrayMediaDataSource(local))
                    } else {
                        setDataSource(context, Uri.parse(audioUrl), headers)
                    }
                    prepareAsync()
                }
            } catch (e: Exception) {
                _currentlyPlayingId.value = null
                _isBuffering.value = false
                _message.emit(VOICE_LOAD_FAILED_MESSAGE)
                return@launch
            }
            // 오프라인에서 스트림을 열면 MediaPlayer가 오류도 내지 않고 오래 붙잡고 있다.
            // 그동안 버튼은 로딩만 돈다. 일정 시간 안에 준비되지 않으면 접는다.
            delay(VOICE_PREVIEW_TIMEOUT_MILLIS)
            if (_currentlyPlayingId.value == assetId && _isBuffering.value) {
                mediaPlayer?.reset()
                _currentlyPlayingId.value = null
                _isBuffering.value = false
                _message.emit(VOICE_LOAD_FAILED_MESSAGE)
            }
        }
    }

    private var playJob: Job? = null

    fun stopVoice() {
        // 토큰을 받는 사이에 멈추거나 다른 목소리를 누르면 그 재생은 버린다.
        playJob?.cancel()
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
        videoId: String? = null,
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
                // 목소리와 영상은 배타적이다.
                videoId = videoId?.takeIf { it.isNotBlank() },
            )
            val saved = if (alarmToSave.id == 0) {
                alarmToSave.copy(id = repository.insertAlarm(alarmToSave))
            } else {
                repository.updateAlarm(alarmToSave)
                alarmToSave
            }

            // 지난 시각으로 저장할 수 있다. 예약이 안 잡히면 목록에서도 꺼진 것으로
            // 보여야 한다. 켜진 채 두면 울릴 줄 알고 잠든다. [toggleAlarm]과 같은 규칙.
            val scheduled = scheduler.schedule(saved)
            if (!scheduled) {
                repository.updateAlarm(saved.copy(isEnabled = false))
                _message.emit(PAST_ALARM_MESSAGE)
            }
            stopEditing()

            // 울릴 때는 네트워크를 쓰지 않는다. 지금 목소리를 못 받으면 연결되기 전까지
            // 기본 알람음으로 울리므로 미리 알린다. 연결되면 AlarmVoiceFetcher가 받는다.
            if (scheduled && saved.videoId == null && !alarmVoiceFetcher.ensure(saved.voiceId)) {
                _message.emit(VOICE_NOT_READY_MESSAGE)
            }
        }
    }

    fun toggleAlarm(alarm: MiyaAlarm) {
        val toggled = alarm.copy(isEnabled = !alarm.isEnabled)
        viewModelScope.launch {
            if (!toggled.isEnabled) {
                repository.updateAlarm(toggled)
                scheduler.cancel(toggled)
                return@launch
            }
            // 날짜가 지난 일회성 알람을 켜면 같은 시각의 오늘(남았으면) 또는 내일로 옮긴다.
            val updated = AlarmTimes.reviveExpired(toggled, dateTimeProvider.nowLDT())
            // 그래도 예약이 안 잡히면 스위치만 켜진 채로 두지 않는다. 울릴 것처럼 보이기 때문이다.
            val scheduled = scheduler.schedule(updated)
            repository.updateAlarm(updated.copy(isEnabled = scheduled))
            when {
                !scheduled -> _message.emit(PAST_ALARM_MESSAGE)
                updated.date != toggled.date -> _message.emit(movedMessage(updated))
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

    /** 지난 알람을 켜서 날짜를 옮겼다는 안내. 몰래 옮기면 언제 울릴지 헷갈린다. */
    private fun movedMessage(alarm: MiyaAlarm): String {
        val day = if (alarm.date == dateTimeProvider.nowLocalDate()) "오늘" else "내일"
        return "$day %02d:%02d 알람으로 다시 맞췄어요".format(alarm.time.hour, alarm.time.minute)
    }

    companion object {
        /** 예약이 잡히지 않은 이유는 하나뿐이라, 저장과 켜기가 같은 문구를 쓴다. */
        private const val PAST_ALARM_MESSAGE = "이미 지난 알람입니다\n시간을 다시 정해 주세요"
        private const val VOICE_PREVIEW_TIMEOUT_MILLIS = 10_000L
        private const val VOICE_LOAD_FAILED_MESSAGE = "목소리를 불러오지 못했어요.\n인터넷 연결을 확인해 주세요."
        private const val VOICE_NOT_READY_MESSAGE =
            "목소리를 아직 받지 못했어요.\n인터넷에 연결되기 전까지는 기본 알람음으로 울려요."
        private const val VIDEO_FAILED_MESSAGE = "영상을 받지 못했어요. 인터넷 연결을 확인해 주세요."
    }
}
