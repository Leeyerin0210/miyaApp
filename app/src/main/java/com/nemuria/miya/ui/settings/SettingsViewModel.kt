package com.nemuria.miya.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.ChzzkLoginRepository
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.data.repository.LoginStatus
import com.nemuria.miya.data.repository.MemberUi
import com.nemuria.miya.data.repository.LockedPacks
import com.nemuria.miya.data.repository.SessionLostException
import com.nemuria.miya.domain.model.AppSettings
import com.nemuria.miya.domain.model.Entitlement
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.AppSettingsRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.theme.ThemeManager
import com.nemuria.miya.util.BroadcastAlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 설정 화면 전체가 쓰는 뷰모델.
 *
 * 하위 화면마다 뷰모델을 두면 같은 저장소를 여러 번 구독하게 되고, 화면을 오갈 때마다
 * 값이 잠깐 기본값으로 보였다가 채워진다. 설정 묶음 하나가 한 뷰모델을 공유한다.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettingsRepository: AppSettingsRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val voiceRepository: VoiceRepository,
    private val videoRepository: com.nemuria.miya.domain.repository.VideoRepository,
    private val alarmRepository: com.nemuria.miya.domain.repository.AlarmRepository,
    private val themeRepository: ThemeRepository,
    private val themeManager: ThemeManager,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
    livePushSubscription: com.nemuria.miya.data.push.LivePushSubscription,
    private val loginRepository: ChzzkLoginRepository,
    entitlementRepository: EntitlementRepository,
    packLocks: LockedPacks,
) : ViewModel() {

    /** 방송 토픽 구독이 원하는 상태에 아직 닿지 못했을 때 true. */
    val subscriptionPending: StateFlow<Boolean> = livePushSubscription.pending

    /** 화면 설정에서 지금 적용 중인 테마를 보여주기 위한 값. */
    val appliedTheme: StateFlow<Theme?> = combine(
        themeManager.appliedThemeId,
        themeRepository.getVisibleThemes(),
    ) { appliedId, themes -> themes.find { it.id == appliedId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val settings: StateFlow<AppSettings> = appSettingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val broadcast: StateFlow<BroadcastAlarmSettings> = broadcastSettingsRepository.getSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BroadcastAlarmSettings())

    val dndWindows: StateFlow<List<DndWindow>> = broadcastSettingsRepository.getDndWindows()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 목소리 선택 목록. 개방한 테마의 목소리만 들어온다. */
    val voices: StateFlow<List<VoiceAsset>> = voiceRepository.getAllVoices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * 지금 잠긴 보이스팩(팩 id → 구독 개월수). 이 팩의 목소리는 새로 고를 수 없다.
     * 아직 모르면 null이고, 그동안은 지금 설정된 목소리 말고는 고르지 못한다.
     */
    val lockedPacks: StateFlow<Map<String, Int>?> = packLocks.lockedPacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _storedVoiceBytes = MutableStateFlow(0L)
    val storedVoiceBytes: StateFlow<Long> = _storedVoiceBytes.asStateFlow()

    private val _storedVideoBytes = MutableStateFlow(0L)
    val storedVideoBytes: StateFlow<Long> = _storedVideoBytes.asStateFlow()

    init {
        refreshStorage()
    }

    // ---- 알람 ----

    fun setSnooze(minutes: Int, count: Int) = update { it.copy(snoozeMinutes = minutes, snoozeCount = count) }

    fun setAlarmVolume(volume: Int) = update { it.copy(alarmVolume = volume.coerceIn(0, 100)) }

    fun setVibrate(enabled: Boolean) = update { it.copy(vibrate = enabled) }

    fun setAutoStop(minutes: Int) = update { it.copy(autoStopMinutes = minutes) }

    fun setDefaultVoice(voiceId: String) = update { it.copy(defaultVoiceId = voiceId) }

    /**
     * 영상 보관 한도를 바꾼다. 줄였으면 그 자리에서 한도에 맞춘다 —
     * 다음에 앱을 열 때까지 기다리면 방금 정한 값이 화면에 반영되지 않는다.
     */
    fun setVideoLimit(limitMb: Int) {
        viewModelScope.launch {
            appSettingsRepository.update { it.copy(videoLimitMb = limitMb) }
            videoRepository.pruneToLimit(inUseVideoIds(), limitMb)
            refreshStorage()
        }
    }

    // ---- 화면 ----

    fun setDarkMode(enabled: Boolean) = update { it.copy(darkMode = enabled) }

    // ---- 방송 알림 ----

    fun setBroadcastEnabled(enabled: Boolean) {
        viewModelScope.launch {
            broadcastSettingsRepository.setEnabled(enabled)
            broadcastAlarmScheduler.sync()
        }
    }

    fun setGuerrillaMode(mode: com.nemuria.miya.domain.model.GuerrillaMode) {
        viewModelScope.launch { broadcastSettingsRepository.setGuerrillaMode(mode) }
    }

    fun setBroadcastVoice(voiceId: String) {
        viewModelScope.launch { broadcastSettingsRepository.setVoiceId(voiceId) }
    }

    // ---- 방해금지 시간 ----
    //
    // 저장소는 요일별 창 7개를 갖지만 설정 화면은 하나의 시간대로 보여준다.
    // 시작/종료는 모든 요일에 같은 값을 쓰고, 어느 요일에 적용할지는 요일 칩이 정한다.

    fun setDndEnabled(enabled: Boolean) {
        viewModelScope.launch {
            dndWindows.value.forEach { broadcastSettingsRepository.setDndWindow(it.copy(enabled = enabled)) }
            broadcastAlarmScheduler.sync()
        }
    }

    fun setDndTime(startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            dndWindows.value.forEach {
                broadcastSettingsRepository.setDndWindow(
                    it.copy(startMinute = startMinute, endMinute = endMinute),
                )
            }
            broadcastAlarmScheduler.sync()
        }
    }

    fun toggleDndDay(dayOfWeek: Int) {
        viewModelScope.launch {
            val window = dndWindows.value.find { it.dayOfWeek == dayOfWeek } ?: return@launch
            broadcastSettingsRepository.setDndWindow(window.copy(enabled = !window.enabled))
            broadcastAlarmScheduler.sync()
        }
    }

    // ---- 저장 공간 ----

    fun refreshStorage() {
        viewModelScope.launch {
            _storedVoiceBytes.value = voiceRepository.getStoredBytes()
            _storedVideoBytes.value = videoRepository.getStoredBytes()
        }
    }

    /**
     * 알람이 쓰지 않는 영상을 지운다.
     *
     * 목소리와 달리 전부 지우지 않는다. 영상은 알람이 울리는 순간에 다시 받지
     * 않으므로(그때 네트워크가 없으면 알람이 실패한다), 지금 알람에 걸린 영상을
     * 지우면 그 알람은 기본 알람음으로 바뀐다.
     */
    fun deleteUnusedVideos() {
        viewModelScope.launch {
            videoRepository.deleteUnusedVideos(inUseVideoIds())
            refreshStorage()
        }
    }

    /** 지금 알람들이 쓰는 영상 id. */
    private suspend fun inUseVideoIds(): Set<String> =
        alarmRepository.getAllAlarms().first().mapNotNull { it.videoId }.toSet()

    fun clearStoredVoices() {
        viewModelScope.launch {
            voiceRepository.clearStoredVoices()
            _storedVoiceBytes.value = voiceRepository.getStoredBytes()
        }
    }

    // ---- 계정 ----

    val entitlement: StateFlow<Entitlement> = entitlementRepository.entitlement

    val member: StateFlow<MemberUi?> = loginRepository.observeMember()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val loginStatus: StateFlow<LoginStatus> = loginRepository.loginStatus

    /** "지금 확인"이 알려 준 서버의 마지막 구독 확인 시각(ms). */
    val lastCheckedAt: StateFlow<Long?> = loginRepository.lastCheckedAt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 빌드에 치지직 클라이언트 id가 없으면 false. 버튼을 "준비 중이에요"로 끈다. */
    val loginAvailable: Boolean get() = loginRepository.isAvailable

    private val _accountBusy = MutableStateFlow<AccountAction?>(null)
    val accountBusy: StateFlow<AccountAction?> = _accountBusy.asStateFlow()

    private val _accountMessage = MutableStateFlow<String?>(null)
    val accountMessage: StateFlow<String?> = _accountMessage.asStateFlow()

    fun startLogin(context: Context) {
        _accountMessage.value = null
        loginRepository.start(context)
    }

    fun dismissLoginFailure() = loginRepository.dismissFailure()

    fun refreshAccount() = runAccountAction(AccountAction.Refreshing) {
        loginRepository.refreshNow().fold(
            onSuccess = { if (it.stale) "치지직에서 새로 받아오지 못했어요. 잠시 뒤 다시 확인해 주세요." else null },
            onFailure = { "지금은 확인하지 못했어요. 잠시 뒤 다시 시도해 주세요." },
        )
    }

    fun logout() = runAccountAction(AccountAction.LoggingOut) {
        // 실패하면 치지직 세션이 그대로 남는다. 다시 시도하면 된다.
        loginRepository.logout().fold(
            onSuccess = { null },
            onFailure = { "인터넷에 연결한 뒤 다시 시도해 주세요" },
        )
    }

    fun deleteMyData() = runAccountAction(AccountAction.Deleting) {
        // 지우기에 실패하면 로그인은 그대로다. 지웠는데 익명 세션만 못 만들었으면(드묾) 따로 알린다.
        loginRepository.deleteMyData().fold(
            onSuccess = { "내 기록을 지웠어요." },
            onFailure = {
                if (it is SessionLostException) SESSION_LOST else "기록을 지우지 못했어요. 잠시 뒤 다시 시도해 주세요."
            },
        )
    }

    /** 계정 작업은 한 번에 하나만. 끝나면 [block]이 돌려준 안내를 띄운다. */
    private fun runAccountAction(action: AccountAction, block: suspend () -> String?) {
        if (_accountBusy.value != null) return
        _accountBusy.value = action
        _accountMessage.value = null
        viewModelScope.launch {
            try {
                _accountMessage.value = block()
            } finally {
                _accountBusy.value = null
            }
        }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { appSettingsRepository.update(transform) }
    }
}

/** 계정 화면에서 진행 중인 작업. */
enum class AccountAction { Refreshing, LoggingOut, Deleting }

private const val SESSION_LOST = "인터넷에 연결되면 앱을 다시 열어 주세요"
