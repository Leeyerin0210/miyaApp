package com.nemuria.miya.ui.shop

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val themes: List<Theme> = emptyList(),
    val filteredThemes: List<Theme> = emptyList(),
    val searchQuery: String = "",
    val filter: GalleryFilter = GalleryFilter.ALL,
    val selectedTheme: Theme? = null,
    val themeVoices: List<VoiceAsset> = emptyList(),
    val currentlyPlayingAssetId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    // 첫 프레임용 임시값. 곧 themeManager.appliedThemeId가 실제 값으로 덮는다.
    val appliedThemeId: String = ThemeManager.SEED_THEME_ID,
    val unlockError: String? = null,
    val showCodeDialog: Boolean = false,
    val codeInput: String = "",
    val codeError: String? = null,
    val codeRedeeming: Boolean = false,
    val codeSuccessThemeName: String? = null,
)

@HiltViewModel
class ShopViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val themeManager: ThemeManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState

    private var mediaPlayer: MediaPlayer? = null
    private var voiceJob: Job? = null

    init {
        mediaPlayer = MediaPlayer().apply {
            setOnPreparedListener {
                _uiState.update { it.copy(isBuffering = false, isPlaying = true) }
                start()
            }
            setOnCompletionListener {
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
            }
            setOnErrorListener { _, _, _ ->
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
                true
            }
        }

        viewModelScope.launch {
            themeRepository.getVisibleThemesWithState().collectLatest { themes ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedTheme?.let { sel -> themes.find { it.id == sel.id } }
                    state.copy(
                        themes = themes,
                        filteredThemes = applyGalleryFilter(themes, state.searchQuery, state.filter),
                        selectedTheme = updatedSelected ?: state.selectedTheme,
                    )
                }
            }
        }
        viewModelScope.launch {
            themeManager.appliedThemeId.collectLatest { id ->
                _uiState.update { it.copy(appliedThemeId = id) }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                filteredThemes = applyGalleryFilter(it.themes, query, it.filter),
            )
        }
    }

    fun onFilterChange(filter: GalleryFilter) {
        _uiState.update {
            it.copy(
                filter = filter,
                filteredThemes = applyGalleryFilter(it.themes, it.searchQuery, filter),
            )
        }
    }

    fun selectTheme(theme: Theme?) {
        stopVoice()
        if (theme == null) {
            voiceJob?.cancel()
            _uiState.update { it.copy(selectedTheme = null, themeVoices = emptyList(), unlockError = null) }
            return
        }
        _uiState.update { it.copy(selectedTheme = theme, unlockError = null) }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            themeRepository.getThemeVoices(theme.id).collectLatest { voices ->
                _uiState.update { it.copy(themeVoices = voices) }
            }
        }
    }

    fun unlockTheme(themeId: String) {
        _uiState.update { it.copy(unlockError = null) }
        viewModelScope.launch {
            themeRepository.unlockTheme(themeId).onFailure { e ->
                _uiState.update {
                    it.copy(unlockError = e.message ?: "테마를 받지 못했습니다. 잠시 후 다시 시도해 주세요.")
                }
            }
        }
    }

    /**
     * 보이스팩은 외형이 없어 적용할 수 없다. UI가 버튼을 안 그리는 것과 별개로
     * 여기서도 막아, 잘못된 데이터가 홈 화면을 비우지 못하게 한다.
     */
    fun applyTheme(themeId: String) {
        val theme = _uiState.value.themes.find { it.id == themeId }
        if (theme != null && !theme.isApplicable) return
        viewModelScope.launch { themeManager.setAppliedTheme(themeId) }
    }

    fun playVoice(assetId: String, audioUrl: String) {
        val st = _uiState.value
        if (st.currentlyPlayingAssetId == assetId && (st.isPlaying || st.isBuffering)) {
            stopVoice(); return
        }
        stopVoice()
        if (audioUrl.isBlank()) return
        _uiState.update { it.copy(currentlyPlayingAssetId = assetId, isBuffering = true, isPlaying = false) }
        try {
            mediaPlayer?.apply { reset(); setDataSource(audioUrl); prepareAsync() }
        } catch (e: Exception) {
            _uiState.update { it.copy(currentlyPlayingAssetId = null, isBuffering = false, isPlaying = false) }
        }
    }

    fun stopVoice() {
        if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        mediaPlayer?.reset()
        _uiState.update { it.copy(currentlyPlayingAssetId = null, isPlaying = false, isBuffering = false) }
    }

    fun openCodeDialog() { _uiState.update { it.copy(showCodeDialog = true, codeInput = "", codeError = null, codeSuccessThemeName = null, codeRedeeming = false) } }
    fun closeCodeDialog() { _uiState.update { it.copy(showCodeDialog = false) } }
    fun onCodeInputChange(v: String) { _uiState.update { it.copy(codeInput = v, codeError = null) } }

    fun submitCode() {
        val code = _uiState.value.codeInput.trim()
        if (code.isBlank()) { _uiState.update { it.copy(codeError = "코드를 입력해 주세요.") }; return }
        _uiState.update { it.copy(codeRedeeming = true, codeError = null) }
        viewModelScope.launch {
            val result = themeRepository.redeemCode(code)
            result.onSuccess { theme ->
                _uiState.update { it.copy(codeRedeeming = false, codeSuccessThemeName = theme.name) }
            }.onFailure { e ->
                _uiState.update { it.copy(codeRedeeming = false, codeError = e.message ?: "개방에 실패했습니다.") }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
