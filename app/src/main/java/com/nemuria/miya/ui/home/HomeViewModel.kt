package com.nemuria.miya.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val mainImageUrl: String? = null,
    val daysSinceMeeting: Long = 0,
    val upcomingAnniversary: String = "생일",
    val daysToAnniversary: Long = 0,
    val vtuberName: String = "미야",
    val isStreamOnline: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val dateTimeProvider: DateTimeProvider,
    private val themeManager: ThemeManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    init {
        // 적용 테마의 메인 이미지 반영
        viewModelScope.launch {
            themeManager.currentMainImageUrl.collectLatest { url ->
                _uiState.update { it.copy(mainImageUrl = url) }
            }
        }
        // D-Day 계산 (기념일 데이터는 추후 themes 문서 연동; 현재는 고정 기준일)
        val today: LocalDate = dateTimeProvider.nowLocalDate()
        val meetingDate = LocalDate.of(2024, 1, 1)
        _uiState.update {
            it.copy(
                daysSinceMeeting = DDayCalculator.getDaysSince(meetingDate, today),
                daysToAnniversary = DDayCalculator.getDaysUntil(LocalDate.of(today.year, 10, 15), today),
            )
        }
    }
}
