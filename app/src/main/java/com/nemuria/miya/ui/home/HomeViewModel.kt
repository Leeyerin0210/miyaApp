package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.ThemeManager
import com.nemuria.miya.util.DDayCalculator
import com.nemuria.miya.util.DateTimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val unlockedThemes: List<Theme> = emptyList(),
    val currentIndex: Int = 0,
    val daysSinceMeeting: Long = 0,
    val upcomingAnniversary: String = "",
    val daysToAnniversary: Long = 0,
    val vtuberName: String = "로드 중...",
    val isStreamOnline: Boolean = false,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val dateTimeProvider: DateTimeProvider,
        private val themeRepository: ThemeRepository,
        private val themeManager: ThemeManager,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(HomeUiState())
        val uiState: StateFlow<HomeUiState> = _uiState

        init {
            observeUnlockedThemes()
        }

        private fun observeUnlockedThemes() {
            viewModelScope.launch {
                // 로그인된 유저가 개방한 테마들만 표시
                themeRepository.getUnlockedThemes().collectLatest { themes ->
                    if (themes.isNotEmpty()) {
                        _uiState.update { it.copy(unlockedThemes = themes) }
                        // 초기 로드 시 첫 번째 테마 콘텐츠 반영
                        val currentTheme = themes[_uiState.value.currentIndex.coerceIn(themes.indices)]
                        updateThemeContent(currentTheme)
                    } else {
                        // 개방한 테마가 전무할 때 빈 화면 안내
                        _uiState.update {
                            it.copy(
                                unlockedThemes = emptyList(),
                                vtuberName = "개방한 테마가 없습니다."
                            )
                        }
                    }
                }
            }
        }

        fun onPageChanged(index: Int) {
            val currentThemes = _uiState.value.unlockedThemes
            if (index in currentThemes.indices && index != _uiState.value.currentIndex) {
                val selectedTheme = currentThemes[index]

                // 1. 즉시 인덱스 업데이트 (UI 동기화)
                _uiState.update { it.copy(currentIndex = index) }

                // 2. 비동기 테마 및 콘텐츠 업데이트
                updateThemeContent(selectedTheme)
            }
        }

        private fun updateThemeContent(theme: Theme) {
            // Firestore 리스너 교체 (기존 리스너는 ThemeManager 내부에서 처리됨)
            themeManager.observeAppliedTheme()

            val today = dateTimeProvider.nowLocalDate()

            // 스트리머 ID별 더미 데이터 (프로토타입용)
            val meetingDate = when (theme.id) {
                "nemuria_miya" -> LocalDate.of(2024, 1, 1)
                "chzzk_streamer_1" -> LocalDate.of(2023, 5, 20)
                else -> LocalDate.of(2024, 1, 1)
            }

            val daysSince = DDayCalculator.getDaysSince(meetingDate, today)

            _uiState.update {
                it.copy(
                    vtuberName = theme.name,
                    daysSinceMeeting = daysSince,
                    upcomingAnniversary = "생일",
                    daysToAnniversary = DDayCalculator.getDaysUntil(LocalDate.of(today.year, 10, 15), today),
                    isStreamOnline = false
                )
            }
        }
    }
