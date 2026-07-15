package com.nemuria.miya.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.util.BroadcastAlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val dndWindows: List<DndWindow> = emptyList(),
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val settingsRepository: BroadcastSettingsRepository,
    private val broadcastAlarmScheduler: BroadcastAlarmScheduler,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = settingsRepository.getDndWindows()
        .map { windows -> ProfileUiState(dndWindows = windows) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUiState())

    fun setDndWindow(window: DndWindow) {
        viewModelScope.launch {
            settingsRepository.setDndWindow(window)
            broadcastAlarmScheduler.sync()
        }
    }

    /** 모든 요일에 같은 시작/종료 시간을 적용하고 켠다. */
    fun applyDndToAllDays(startMinute: Int, endMinute: Int) {
        viewModelScope.launch {
            uiState.value.dndWindows.forEach { window ->
                settingsRepository.setDndWindow(
                    window.copy(enabled = true, startMinute = startMinute, endMinute = endMinute),
                )
            }
            broadcastAlarmScheduler.sync()
        }
    }
}
