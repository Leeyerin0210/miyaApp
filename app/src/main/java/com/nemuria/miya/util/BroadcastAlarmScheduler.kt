package com.nemuria.miya.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nemuria.miya.data.push.LivePushSubscription
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 방송 알림 동기화 진입점.
 * 예전 버전의 정각 예약을 한 번 정리하고, 푸시 토픽 구독을 설정에 맞춘다.
 * 앱 시작·부팅·설정 변경 때마다 불리므로 구독 상태도 그때 맞춰진다.
 */
@Singleton
class BroadcastAlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settingsRepository: BroadcastSettingsRepository,
        private val alarmScheduler: AlarmScheduler,
        private val livePushSubscription: LivePushSubscription,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences("miya_broadcast_alarms", Context.MODE_PRIVATE)

        private val legacyCleanup = LegacyBroadcastCleanup(
            readIds = { prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()) ?: emptySet() },
            clearIds = { prefs.edit { putStringSet(KEY_SCHEDULED_IDS, emptySet()) } },
            cancel = { alarmScheduler.cancelExact(it, isBroadcast = true) },
        )

        suspend fun sync() {
            legacyCleanup.run()
            val settings = settingsRepository.getSettings().first()
            livePushSubscription.reconcile(settings.enabled)
        }

        companion object {
            private const val KEY_SCHEDULED_IDS = "scheduled_broadcast_ids"
        }
    }
