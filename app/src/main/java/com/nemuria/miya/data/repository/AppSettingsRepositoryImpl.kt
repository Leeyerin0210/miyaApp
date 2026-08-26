package com.nemuria.miya.data.repository

import com.nemuria.miya.data.local.AppSettingsEntity
import com.nemuria.miya.data.local.SettingsDao
import com.nemuria.miya.domain.model.AppSettings
import com.nemuria.miya.domain.repository.AppSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AppSettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao,
) : AppSettingsRepository {

    // 행이 아직 없으면 기본값을 준다. 첫 실행에 빈 화면이 뜨지 않게 하려고
    // 미리 행을 심지 않고, 유저가 값을 바꾸는 순간에만 기록한다.
    override fun getSettings(): Flow<AppSettings> =
        settingsDao.getAppSettings().map { it.toDomain() }

    override suspend fun getSettingsOnce(): AppSettings =
        settingsDao.getAppSettingsOnce().toDomain()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = settingsDao.getAppSettingsOnce().toDomain()
        settingsDao.upsertAppSettings(transform(current).toEntity())
    }
}

private fun AppSettingsEntity?.toDomain(): AppSettings = this?.let {
    AppSettings(
        snoozeMinutes = it.snoozeMinutes,
        snoozeCount = it.snoozeCount,
        alarmVolume = it.alarmVolume,
        vibrate = it.vibrate,
        autoStopMinutes = it.autoStopMinutes,
        defaultVoiceId = it.defaultVoiceId,
        darkMode = it.darkMode,
        analyticsEnabled = it.analyticsEnabled,
        videoLimitMb = it.videoLimitMb,
    )
} ?: AppSettings()

private fun AppSettings.toEntity(): AppSettingsEntity = AppSettingsEntity(
    id = 0,
    snoozeMinutes = snoozeMinutes,
    snoozeCount = snoozeCount,
    alarmVolume = alarmVolume,
    vibrate = vibrate,
    autoStopMinutes = autoStopMinutes,
    defaultVoiceId = defaultVoiceId,
    darkMode = darkMode,
    analyticsEnabled = analyticsEnabled,
    videoLimitMb = videoLimitMb,
)
