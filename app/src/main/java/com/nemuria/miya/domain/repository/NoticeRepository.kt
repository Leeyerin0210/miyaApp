package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.Notice
import kotlinx.coroutines.flow.Flow

interface NoticeRepository {
    /** 고정 먼저, 그다음 최신순으로 정렬된 공지. */
    fun getNotices(): Flow<List<Notice>>
}
