package com.nemuria.miya.ui.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.AppUpdateRepository
import com.nemuria.miya.domain.model.AppUpdateInfo
import com.nemuria.miya.domain.model.shouldOfferUpdate
import com.nemuria.miya.receiver.AppUpdateInstallReceiver
import com.nemuria.miya.receiver.AppUpdateInstallReceiver.InstallStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 업데이트 안내창이 지금 무엇을 하고 있는지. */
sealed interface UpdatePhase {
    /** 업데이트를 할지 묻는 중. */
    data object Offer : UpdatePhase

    /** "출처를 알 수 없는 앱" 허용이 필요하다. 설정에서 돌아오면 이어서 받는다. */
    data object NeedsPermission : UpdatePhase

    data class Downloading(val progress: Float) : UpdatePhase

    /** 안드로이드 설치 화면이 떠 있거나 설치 중. */
    data object Installing : UpdatePhase

    data class Failed(val message: String) : UpdatePhase
}

data class AppUpdateUiState(
    /** null이면 안내창을 띄우지 않는다. */
    val info: AppUpdateInfo? = null,
    val phase: UpdatePhase = UpdatePhase.Offer,
)

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val repository: AppUpdateRepository,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("miya_update", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(AppUpdateUiState())
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()
    private var watchJob: Job? = null

    init {
        repository.clearDownloads()
        viewModelScope.launch {
            AppUpdateInstallReceiver.status.collect { status ->
                when (status) {
                    is InstallStatus.Failed -> _uiState.update { it.copy(phase = UpdatePhase.Failed(status.message)) }
                    InstallStatus.Cancelled -> _uiState.update { it.copy(phase = UpdatePhase.Offer) }
                    else -> Unit
                }
            }
        }
    }

    /** 세션이 생긴 뒤에 부른다. 세션 전에는 규칙이 문서를 막는다. */
    fun startWatching() {
        if (watchJob != null) return
        watchJob = viewModelScope.launch {
            repository.latest().collect { info ->
                val dismissed = prefs.getInt(KEY_DISMISSED, -1).takeIf { it >= 0 }
                val offer = shouldOfferUpdate(info, repository.installedVersionCode, dismissed)
                _uiState.update { state ->
                    when {
                        !offer -> AppUpdateUiState()
                        // 받는 중에 문서가 다시 와도 진행을 끊지 않는다.
                        state.info?.versionCode == info?.versionCode -> state.copy(info = info)
                        else -> AppUpdateUiState(info = info)
                    }
                }
            }
        }
    }

    fun update() {
        val info = _uiState.value.info ?: return
        if (!repository.canInstall()) {
            _uiState.update { it.copy(phase = UpdatePhase.NeedsPermission) }
            return
        }
        AppUpdateInstallReceiver.reset()
        _uiState.update { it.copy(phase = UpdatePhase.Downloading(0f)) }
        viewModelScope.launch {
            runCatching {
                val apk = repository.download(info) { progress ->
                    _uiState.update { it.copy(phase = UpdatePhase.Downloading(progress)) }
                }
                _uiState.update { it.copy(phase = UpdatePhase.Installing) }
                repository.install(apk)
            }.onFailure { e ->
                _uiState.update {
                    it.copy(phase = UpdatePhase.Failed(e.message ?: "업데이트를 받지 못했어요"))
                }
            }
        }
    }

    /** "나중에". 이 버전은 다시 묻지 않는다. 더 새 버전이 오면 다시 묻는다. */
    fun dismiss() {
        val info = _uiState.value.info ?: return
        if (info.required) return
        prefs.edit().putInt(KEY_DISMISSED, info.versionCode).apply()
        _uiState.value = AppUpdateUiState()
    }

    /** 설정에서 허용하고 돌아왔을 때. */
    fun onReturnedFromSettings() {
        if (_uiState.value.phase == UpdatePhase.NeedsPermission && repository.canInstall()) update()
    }

    private companion object {
        const val KEY_DISMISSED = "dismissedVersionCode"
    }
}
