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
    val selectedTheme: Theme? = null,
    val themeVoices: List<VoiceAsset> = emptyList(),
    val currentlyPlayingAssetId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val appliedThemeId: String = ThemeManager.DEFAULT_THEME_ID,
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
                        filteredThemes = filter(themes, state.searchQuery),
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
        _uiState.update { it.copy(searchQuery = query, filteredThemes = filter(it.themes, query)) }
    }

    private fun filter(themes: List<Theme>, query: String): List<Theme> {
        if (query.isBlank()) return themes
        return themes.filter { it.name.contains(query, ignoreCase = true) }
    }

    fun selectTheme(theme: Theme?) {
        stopVoice()
        if (theme == null) {
            voiceJob?.cancel()
            _uiState.update { it.copy(selectedTheme = null, themeVoices = emptyList()) }
            return
        }
        _uiState.update { it.copy(selectedTheme = theme) }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            themeRepository.getThemeVoices(theme.id).collectLatest { voices ->
                _uiState.update { it.copy(themeVoices = voices) }
            }
        }
    }

    fun unlockTheme(themeId: String) {
        viewModelScope.launch { themeRepository.unlockTheme(themeId) }
    }

    fun applyTheme(themeId: String) {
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

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
