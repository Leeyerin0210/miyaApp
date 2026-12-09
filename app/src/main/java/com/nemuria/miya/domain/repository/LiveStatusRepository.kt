package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.LiveSnapshot
import kotlinx.coroutines.flow.Flow

interface LiveStatusRepository {
    /** `liveStatus/miya`를 따라간다. 문서가 없거나 값이 깨져 있으면 null. */
    fun observe(): Flow<LiveSnapshot?>
}
