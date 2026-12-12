package com.nemuria.miya.ui.shop

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.data.repository.ChzzkLoginRepository
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.data.repository.FirebaseSession
import com.nemuria.miya.data.repository.ThemeAssetPreloader
import com.nemuria.miya.domain.model.Entitlement
import com.nemuria.miya.domain.model.SubscriberLock
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.domain.repository.VoicePackRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import com.nemuria.miya.ui.alarm.ByteArrayMediaDataSource
import com.nemuria.miya.ui.theme.ThemeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GalleryUiState(
    val themes: List<Theme> = emptyList(),
    val filteredThemes: List<Theme> = emptyList(),
    val packs: List<VoicePack> = emptyList(),
    val searchQuery: String = "",
    /** 꾹 눌러 연 미리보기 시트의 테마 id. 없으면 null. */
    val previewThemeId: String? = null,
    /** 펼쳐 둔 보이스팩. 한 번에 하나만 펼친다. 여럿 펼치면 목록이 길어져 어디를 보는지 잃는다. */
    val expandedPackId: String? = null,
    /** 보이스팩 행의 `목소리 N개`와 미리듣기에 쓰는, packId로 묶은 목소리. */
    val voicesByPack: Map<String, List<VoiceAsset>> = emptyMap(),
    val currentlyPlayingAssetId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    // 첫 프레임용 임시값. 곧 themeManager.appliedThemeId가 실제 값으로 덮는다.
    val appliedThemeId: String = ThemeManager.SEED_THEME_ID,
    /** 잠금 판정에 쓰는 로그인·구독 상태. 첫 프레임 뒤 [EntitlementRepository]의 값으로 바뀐다. */
    val entitlement: Entitlement = Entitlement(signedIn = false, subMonth = null, channelId = null, resolved = false),
    /** 잠긴 테마·보이스팩을 눌러 띄운 시트. 없으면 null. */
    val lockedItem: LockedItem? = null,
    /** 시트의 "지금 확인"이 서버를 기다리는 중. */
    val refreshing: Boolean = false,
    /** 시트의 "지금 확인" 결과 안내. */
    val refreshMessage: String? = null,
    /** 적용하려고 이미지·글꼴을 받는 중인 테마. 받는 동안 카드와 시트 버튼에 로딩을 띄운다. */
    val applyingThemeId: String? = null,
) {
    /** 이 개월수부터 열리는 것이 지금 잠겨 있는지. */
    fun isLocked(minSubMonth: Int): Boolean = !SubscriberLock.isUnlocked(minSubMonth, entitlement)

    /** 미리보기 시트에 띄울 테마. 열려 있지 않거나 목록에서 사라졌으면 null. */
    fun previewTheme(): Theme? = previewThemeId?.let { id -> themes.firstOrNull { it.id == id } }

    /** 미리보기 테마에 걸린 보이스팩. 미리보기가 없으면 빈 목록. */
    fun previewPacks(): List<VoicePack> =
        previewTheme()?.let { packsForTheme(it, themes, packs) }.orEmpty()
}

@HiltViewModel
class ShopViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val voicePackRepository: VoicePackRepository,
    private val voiceRepository: VoiceRepository,
    private val themeManager: ThemeManager,
    private val session: FirebaseSession,
    private val entitlementRepository: EntitlementRepository,
    private val loginRepository: ChzzkLoginRepository,
    private val themeAssetPreloader: ThemeAssetPreloader,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** 화면에 토스트로 띄울 한 줄 안내. */
    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val message: SharedFlow<String> = _message.asSharedFlow()

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState

    private var mediaPlayer: MediaPlayer? = null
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
                // 받아 두지 않은 목소리는 서버에서 바로 튼다. 오프라인이면 여기로 온다.
                // 조용히 멈추면 버튼이 고장 난 것처럼 보인다.
                _message.tryEmit(VOICE_LOAD_FAILED_MESSAGE)
                true
            }
        }

        viewModelScope.launch {
            // 보이스팩 행이 목소리 개수와 미리듣기를 함께 보여줘야 해서 목소리를 같이 본다.
            // getAllVoices()는 앱 스코프 shareIn이라 알람 화면이 이미 떠 있으면
            // 리스너가 늘지 않는다. 새 저장소 메서드도 새 질의도 필요 없다.
            combine(
                themeRepository.getVisibleThemes(),
                voicePackRepository.getVisiblePacks(),
                voiceRepository.getAllVoices(),
            ) { themes, packs, voices -> Triple(themes, packs, voices) }
                .collectLatest { (themes, packs, voices) ->
                    // 보고 있던 테마가 사라져 시트가 닫히면 재생 중인 목소리도 멈춘다.
                    if (_uiState.value.previewThemeId?.let { id -> themes.none { it.id == id } } == true) stopVoice()
                    _uiState.update { state ->
                        val gone = state.previewThemeId != null && themes.none { it.id == state.previewThemeId }
                        state.copy(
                            themes = themes,
                            filteredThemes = filterByName(themes, state.searchQuery) { it.name },
                            packs = packs,
                            // 보고 있던 테마가 사라졌으면 시트도 닫는다.
                            previewThemeId = state.previewThemeId?.takeIf { id -> themes.any { it.id == id } },
                            expandedPackId = if (gone) null else state.expandedPackId,
                            // 작업 중인 팩의 목소리도 맵에 들어가지만, 보이는 팩의 행을
                            // 그릴 때만 꺼내 쓰므로 걸러낼 필요가 없다.
                            voicesByPack = voices.groupBy { it.packId },
                        )
                    }
                }
        }
        viewModelScope.launch {
            themeManager.appliedThemeId.collectLatest { id ->
                _uiState.update { it.copy(appliedThemeId = id) }
            }
        }
        viewModelScope.launch {
            entitlementRepository.entitlement.collectLatest { e ->
                _uiState.update { state ->
                    // 펼쳐 둔 보이스팩이 잠기면(로그아웃·구독 종료) 접는다.
                    val expanded = state.expandedPackId?.takeUnless { id ->
                        state.packs.any { it.id == id && !SubscriberLock.isUnlocked(it.minSubMonth, e) }
                    }
                    state.copy(entitlement = e, expandedPackId = expanded)
                }
            }
        }
    }

    /** 빌드에 치지직 클라이언트 id가 없으면 false. 시트의 로그인 버튼을 끈다. */
    val loginAvailable: Boolean get() = loginRepository.isAvailable

    fun onSearchQueryChange(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                filteredThemes = filterByName(it.themes, query) { theme -> theme.name },
            )
        }
    }

    /** 테마를 꾹 눌러 보이스팩 미리보기 시트를 연다. 이전 재생과 펼침은 비운다. */
    fun openPreview(theme: Theme) {
        stopVoice()
        _uiState.update { it.copy(previewThemeId = theme.id, expandedPackId = null) }
    }

    fun closePreview() {
        stopVoice()
        _uiState.update { it.copy(previewThemeId = null, expandedPackId = null) }
    }

    /**
     * 보이스팩을 펼치거나 접는다. 다른 팩을 누르면 그쪽으로 옮겨 간다.
     * 잠긴 팩은 펼치지 않고 잠금 시트를 띄운다 — 목소리 파일은 서버가 막아 미리듣기도 안 된다.
     */
    fun togglePack(pack: VoicePack) {
        stopVoice()
        if (_uiState.value.isLocked(pack.minSubMonth)) {
            showLocked(LockedItem(pack.name, pack.minSubMonth))
            return
        }
        _uiState.update {
            it.copy(expandedPackId = if (it.expandedPackId == pack.id) null else pack.id)
        }
    }

    /** 테마를 적용한다. 잠긴 테마는 적용하지 않고 잠금 시트를 띄운다. */
    fun applyTheme(theme: Theme) {
        if (_uiState.value.isLocked(theme.minSubMonth)) {
            showLocked(LockedItem(theme.name, theme.minSubMonth))
            return
        }
        if (theme.id == _uiState.value.appliedThemeId) return
        if (_uiState.value.applyingThemeId != null) return
        // 이미지·글꼴을 다 받은 뒤에만 적용한다([ThemeAssetPreloader] 참고). 못 받으면
        // 지금 테마를 그대로 두고 알린다. 반쯤 바뀐 화면보다 안 바뀐 화면이 낫다.
        _uiState.update { it.copy(applyingThemeId = theme.id) }
        viewModelScope.launch {
            val ready = themeAssetPreloader.preload(theme)
            _uiState.update { it.copy(applyingThemeId = null) }
            if (ready) {
                themeManager.setAppliedTheme(theme.id)
            } else {
                _message.emit(THEME_ASSETS_FAILED_MESSAGE)
            }
        }
    }

    private fun showLocked(item: LockedItem) {
        // 시트 두 장이 겹치지 않게 미리보기는 닫고, 재생 중인 목소리와 펼침도 정리한다.
        if (_uiState.value.previewThemeId != null) stopVoice()
        _uiState.update { it.copy(lockedItem = item, refreshMessage = null, previewThemeId = null, expandedPackId = null) }
    }

    fun dismissLocked() {
        _uiState.update { it.copy(lockedItem = null, refreshMessage = null) }
    }

    /** 치지직 로그인을 시작한다. 로그인을 마치면 앱이 설정 > 계정으로 옮겨 간다. */
    fun startLogin(activityContext: Context) {
        loginRepository.start(activityContext)
    }

    /**
     * 시트의 "지금 확인". 서버에 구독을 다시 확인시키고 결과를 알린다. 열렸으면 시트가
     * 열림 상태로 바뀌므로 따로 말하지 않고, 아직 잠겨 있으면 그렇다고 말한다.
     */
    fun refreshLock() {
        val item = _uiState.value.lockedItem ?: return
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true, refreshMessage = null) }
        viewModelScope.launch {
            val message = loginRepository.refreshNow().fold(
                onSuccess = { result ->
                    val stillLocked = !SubscriberLock.isUnlocked(item.minSubMonth, entitlementRepository.entitlement.value)
                    when {
                        !stillLocked -> null
                        result.stale -> "치지직에서 새로 받아오지 못했어요. 잠시 뒤 다시 확인해 주세요."
                        else -> "확인했지만 아직 열리지 않았어요"
                    }
                },
                onFailure = { "지금은 확인하지 못했어요. 잠시 뒤 다시 시도해 주세요." },
            )
            _uiState.update { it.copy(refreshing = false, refreshMessage = message) }
        }
    }

    fun playVoice(assetId: String, audioUrl: String) {
        val st = _uiState.value
        if (st.currentlyPlayingAssetId == assetId && (st.isPlaying || st.isBuffering)) {
            stopVoice(); return
        }
        stopVoice()
        if (audioUrl.isBlank()) return
        _uiState.update { it.copy(currentlyPlayingAssetId = assetId, isBuffering = true, isPlaying = false) }
        // 토큰 없는 Storage URL이라 구독자 전용 파일은 로그인 토큰을 헤더로 붙여야 열린다([FirebaseSession.storageHeaders]).
        playJob = viewModelScope.launch {
            // 알람용으로 받아 둔 목소리는 기기에서 바로 튼다. 오프라인에서도 들린다.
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
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isBuffering = false, isPlaying = false) }
                _message.emit(VOICE_LOAD_FAILED_MESSAGE)
                return@launch
            }
            // 오프라인에서 스트림을 열면 MediaPlayer가 오류도 내지 않고 오래 붙잡고 있다.
            // 그동안 버튼은 로딩만 돈다. 일정 시간 안에 준비되지 않으면 접는다.
            delay(VOICE_PREVIEW_TIMEOUT_MILLIS)
            val st = _uiState.value
            if (st.currentlyPlayingAssetId == assetId && st.isBuffering) {
                mediaPlayer?.reset()
                _uiState.update { it.copy(currentlyPlayingAssetId = null, isBuffering = false, isPlaying = false) }
                _message.emit(VOICE_LOAD_FAILED_MESSAGE)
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

    private companion object {
        const val THEME_ASSETS_FAILED_MESSAGE = "테마 이미지를 받지 못했어요.\n인터넷에 연결되면 다시 적용해 주세요."
        const val VOICE_PREVIEW_TIMEOUT_MILLIS = 10_000L
        const val VOICE_LOAD_FAILED_MESSAGE = "목소리를 불러오지 못했어요.\n인터넷 연결을 확인해 주세요."
    }

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
