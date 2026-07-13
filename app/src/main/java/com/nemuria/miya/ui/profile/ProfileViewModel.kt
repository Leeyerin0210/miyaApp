package com.nemuria.miya.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.util.BroadcastAlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val settings: BroadcastAlarmSettings = BroadcastAlarmSettings(),
    val dndWindows: List<DndWindow> = emptyList(),
    val availableVoices: List<VoiceAsset> = emptyList(),
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val settingsRepository: BroadcastSettingsRepository,
    private val voiceRepository: VoiceRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        settingsRepository.getSettings(),
        settingsRepository.getDndWindows(),
        voiceRepository.getAllVoices(),
    ) { settings, windows, voices ->
        ProfileUiState(settings = settings, dndWindows = windows, availableVoices = voices)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUiState())

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setEnabled(enabled)
            broadcastAlarmScheduler.sync()
        }
    }

    fun setVoiceId(voiceId: String) {
        viewModelScope.launch {
            settingsRepository.setVoiceId(voiceId)
            kotlin.runCatching {
                uiState.value.availableVoices.find { it.id == voiceId }?.let {
                    voiceRepository.downloadAndStoreVoice(it)
                }
            }
            broadcastAlarmScheduler.sync()
        }
    }

    fun setDndWindow(window: DndWindow) {
        viewModelScope.launch {
            settingsRepository.setDndWindow(window)
            broadcastAlarmScheduler.sync()
        }
    }
}
