package com.nemuria.miya.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.domain.repository.ScheduleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 미야 방송 편성표를 기반으로 정각 음성 알람을 동기화한다.
 * 전역 설정이 꺼져 있으면 전체 취소, 켜져 있으면 향후 14일 이내 방송(방해금지 제외)을 예약한다.
 */
@Singleton
class BroadcastAlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val scheduleRepository: ScheduleRepository,
        private val settingsRepository: BroadcastSettingsRepository,
        private val alarmScheduler: AlarmScheduler,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences("miya_broadcast_alarms", Context.MODE_PRIVATE)

        suspend fun sync() {
            val settings = settingsRepository.getSettings().first()
            val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()) ?: emptySet()

            if (!settings.enabled) {
                previousIds.forEach { id -> alarmScheduler.cancelExact(requestCode(id), isBroadcast = true) }
                prefs.edit { putStringSet(KEY_SCHEDULED_IDS, emptySet()) }
                return
            }

            val windows = settingsRepository.getDndWindows().first()
            val now = LocalDateTime.now()
            val horizon = now.plusDays(14)

            val schedules = scheduleRepository.getAllSchedules().first()
            val upcoming = schedules.mapNotNull { schedule ->
                val startTime = schedule.startTime ?: return@mapNotNull null
                val dt = LocalDateTime.of(schedule.date, startTime)
                if (dt.isAfter(now) && dt.isBefore(horizon)) schedule to dt else null
            }

            val nextIds = mutableSetOf<String>()
            upcoming.forEach { (schedule, dt) ->
                if (DndChecker.isBlocked(dt, windows)) return@forEach

                val triggerAtMillis = dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                alarmScheduler.scheduleExact(
                    requestCode = requestCode(schedule.id),
                    triggerAtMillis = triggerAtMillis,
                    voiceId = settings.voiceId,
                    title = "미야 방송: ${schedule.title}",
                    isBroadcast = true,
                )
                nextIds.add(schedule.id)
            }

            (previousIds - nextIds).forEach { id -> alarmScheduler.cancelExact(requestCode(id), isBroadcast = true) }
            prefs.edit { putStringSet(KEY_SCHEDULED_IDS, nextIds) }
        }

        private fun requestCode(scheduleId: String): Int = scheduleId.hashCode()

        companion object {
            private const val KEY_SCHEDULED_IDS = "scheduled_broadcast_ids"
        }
    }
