package com.nemuria.miya.domain.repository

import com.nemuria.miya.domain.model.DDay
import kotlinx.coroutines.flow.Flow

interface DDayRepository {
    fun getDDays(): Flow<List<DDay>>
}
