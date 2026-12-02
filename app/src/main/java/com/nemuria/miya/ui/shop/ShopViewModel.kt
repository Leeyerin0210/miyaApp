package com.nemuria.miya.ui.shop

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.FirebaseSession
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val themes: List<Theme> = emptyList(),
    val filteredThemes: List<Theme> = emptyList(),
    val searchQuery: String = "",
    // 화면 제목과 하단 탭 이름이 모두 "테마"라, 첫 화면이 보이스팩이면 어긋난다.
    val filter: GalleryFilter = GalleryFilter.SKIN,
    val selectedTheme: Theme? = null,
    val themeVoices: List<VoiceAsset> = emptyList(),
    /** 보이스팩 행의 `목소리 N개`와 미리듣기에 쓰는, themeId로 묶은 목소리. */
    val voicesByPack: Map<String, List<VoiceAsset>> = emptyMap(),
    val currentlyPlayingAssetId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    // 첫 프레임용 임시값. 곧 themeManager.appliedThemeId가 실제 값으로 덮는다.
    val appliedThemeId: String = ThemeManager.SEED_THEME_ID,
)

@HiltViewModel
class ShopViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val voiceRepository: VoiceRepository,
    private val themeManager: ThemeManager,
    private val session: FirebaseSession,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState

    private var mediaPlayer: MediaPlayer? = null
    private var voiceJob: Job? = null
    private var playJob: Job? = null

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
            // 보이스팩 행이 목소리 개수와 미리듣기를 함께 보여줘야 해서 목소리를 같이 본다.
            // getAllVoices()는 앱 스코프 shareIn이라 알람 화면이 이미 떠 있으면
            // 리스너가 늘지 않는다. 새 저장소 메서드도 새 질의도 필요 없다.
            combine(
                themeRepository.getVisibleThemes(),
                voiceRepository.getAllVoices(),
            ) { themes, voices -> themes to voices }
                .collectLatest { (themes, voices) ->
                    _uiState.update { state ->
                        val updatedSelected = state.selectedTheme?.let { sel -> themes.find { it.id == sel.id } }
                        state.copy(
                            themes = themes,
                            filteredThemes = applyGalleryFilter(themes, state.searchQuery, state.filter),
                            selectedTheme = updatedSelected ?: state.selectedTheme,
                            // 팩이 아닌 테마의 목소리도 맵에 들어가지만, 행을 그릴 때만
                            // 꺼내 쓰므로 걸러낼 필요가 없다.
                            voicesByPack = voices.groupBy { it.themeId },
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
        // 보이스팩 목록에서 재생 중에 테마 칩으로 넘어가면 소리만 남고 멈출 버튼이
        // 사라진다. 칩을 바꿀 때는 무조건 멈춘다.
        stopVoice()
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
        // 토큰 없는 Storage URL이라 세션 토큰을 헤더로 붙여야 열린다([FirebaseSession.storageHeaders]).
        playJob = viewModelScope.launch {
            val headers = session.storageHeaders()
            try {
                mediaPlayer?.apply {
                    reset()
                    setDataSource(context, Uri.parse(audioUrl), headers)
                    prepareAsync()
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isBuffering = false, isPlaying = false) }
            }
        }
    }

    fun stopVoice() {
        // 토큰을 받는 사이에 멈추거나 다른 목소리를 누르면 그 재생은 버린다.
        playJob?.cancel()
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
