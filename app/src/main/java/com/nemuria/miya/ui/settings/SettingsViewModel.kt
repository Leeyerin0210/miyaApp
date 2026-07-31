package com.nemuria.miya.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.analytics.FirebaseAnalytics
import com.nemuria.miya.domain.model.AppSettings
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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    @ApplicationContext private val context: Context,
    private val appSettingsRepository: AppSettingsRepository,
    private val broadcastSettingsRepository: BroadcastSettingsRepository,
    private val voiceRepository: VoiceRepository,
    private val themeRepository: ThemeRepository,
    private val themeManager: ThemeManager,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {

    /** 화면 설정에서 지금 적용 중인 테마를 보여주기 위한 값. */
    val appliedTheme: StateFlow<Theme?> = combine(
        themeManager.appliedThemeId,
        themeRepository.getVisibleThemesWithState(),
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

    private val _storedVoiceBytes = MutableStateFlow(0L)
    val storedVoiceBytes: StateFlow<Long> = _storedVoiceBytes.asStateFlow()

    init {
        refreshStorage()
    }

    // ---- 알람 ----

    fun setSnooze(minutes: Int, count: Int) = update { it.copy(snoozeMinutes = minutes, snoozeCount = count) }

    fun setAlarmVolume(volume: Int) = update { it.copy(alarmVolume = volume.coerceIn(0, 100)) }

    fun setVibrate(enabled: Boolean) = update { it.copy(vibrate = enabled) }

    fun setAutoStop(minutes: Int) = update { it.copy(autoStopMinutes = minutes) }

    fun setDefaultVoice(voiceId: String) = update { it.copy(defaultVoiceId = voiceId) }

    // ---- 화면 ----

    fun setDarkMode(enabled: Boolean) = update { it.copy(darkMode = enabled) }

    // ---- 수집 동의 ----

    fun setAnalyticsEnabled(enabled: Boolean) {
        // 저장만 하고 끝내면 다음 실행까지 수집이 계속된다. 즉시 SDK에도 반영한다.
        FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(enabled)
        update { it.copy(analyticsEnabled = enabled) }
    }

    // ---- 방송 알림 ----

    fun setBroadcastEnabled(enabled: Boolean) {
        viewModelScope.launch {
            broadcastSettingsRepository.setEnabled(enabled)
            broadcastAlarmScheduler.sync()
        }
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
        viewModelScope.launch { _storedVoiceBytes.value = voiceRepository.getStoredBytes() }
    }

    fun clearStoredVoices() {
        viewModelScope.launch {
            voiceRepository.clearStoredVoices()
            _storedVoiceBytes.value = voiceRepository.getStoredBytes()
        }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { appSettingsRepository.update(transform) }
    }
}
