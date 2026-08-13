package com.nemuria.miya.ui.notice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nemuria.miya.domain.model.Notice
import com.nemuria.miya.domain.repository.NoticeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NoticeViewModel @Inject constructor(
    noticeRepository: NoticeRepository,
) : ViewModel() {

    val notices: StateFlow<List<Notice>> = noticeRepository.getNotices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
