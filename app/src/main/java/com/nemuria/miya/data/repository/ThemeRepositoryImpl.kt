package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.repository.ThemeRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ThemeRepositoryImpl @Inject constructor(
    private val accessibleThemes: AccessibleThemes,
) : ThemeRepository {

    override fun getVisibleThemes(): Flow<List<Theme>> = accessibleThemes.visibleThemes

}
