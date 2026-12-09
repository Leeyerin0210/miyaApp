package com.nemuria.miya.data.repository

import com.nemuria.miya.data.local.BroadcastSettingsEntity
import com.nemuria.miya.data.local.DndWindowEntity
import com.nemuria.miya.data.local.SettingsDao
import com.nemuria.miya.domain.model.BroadcastAlarmSettings
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.domain.model.GuerrillaMode
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class BroadcastSettingsRepositoryImpl @Inject constructor(
    private val settingsDao: SettingsDao,
) : BroadcastSettingsRepository {

    override fun getSettings(): Flow<BroadcastAlarmSettings> =
        settingsDao.getSettings().map { entity ->
            entity?.let { BroadcastAlarmSettings(it.enabled, it.voiceId, GuerrillaMode.fromStored(it.guerrillaMode)) } ?: BroadcastAlarmSettings()
        }

    override fun getDndWindows(): Flow<List<DndWindow>> =
        settingsDao.getDndWindows().map { entities ->
            val byDay = entities.associateBy { it.dayOfWeek }
            (1..7).map { day ->
                byDay[day]?.let { DndWindow(day, it.enabled, it.startMinute, it.endMinute) }
                    ?: DndWindow(dayOfWeek = day)
            }
        }

    override suspend fun setEnabled(enabled: Boolean) {
        val current = settingsDao.getSettings().firstOrNull()
        settingsDao.upsertSettings(
            BroadcastSettingsEntity(
                id = 0,
                enabled = enabled,
                voiceId = current?.voiceId ?: "",
                guerrillaMode = current?.guerrillaMode ?: GuerrillaMode.NOTIFICATION.name,
            ),
        )
    }

    override suspend fun setVoiceId(voiceId: String) {
        val current = settingsDao.getSettings().firstOrNull()
        settingsDao.upsertSettings(
            BroadcastSettingsEntity(
                id = 0,
                enabled = current?.enabled ?: false,
                voiceId = voiceId,
                guerrillaMode = current?.guerrillaMode ?: GuerrillaMode.NOTIFICATION.name,
            ),
        )
    }

    override suspend fun setGuerrillaMode(mode: GuerrillaMode) {
        val current = settingsDao.getSettings().firstOrNull()
        settingsDao.upsertSettings(
            BroadcastSettingsEntity(
                id = 0,
                enabled = current?.enabled ?: false,
                voiceId = current?.voiceId ?: "",
                guerrillaMode = mode.name,
            ),
        )
    }

    override suspend fun setDndWindow(window: DndWindow) {
        settingsDao.upsertDndWindow(
            DndWindowEntity(window.dayOfWeek, window.enabled, window.startMinute, window.endMinute),
        )
    }
}
