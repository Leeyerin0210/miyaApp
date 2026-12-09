package com.nemuria.miya.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nemuria.miya.data.local.SnoozeStore
import com.nemuria.miya.domain.model.PendingSnooze
import com.nemuria.miya.domain.model.SnoozeRestore
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.util.AlarmScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 기기 재부팅 시 등록된 알람을 복구하는 리시버.
 *
 * AlarmManager의 알람은 기기 재부팅 시 초기화됩니다.
 * RECEIVE_BOOT_COMPLETED 인텐트를 받아 Room DB에서 활성 알람 목록을 조회하고
 * AlarmScheduler를 통해 재등록합니다.
 *
 * 추후 로그인 구현 후에도 이 로직은 변경 불필요합니다.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var alarmScheduler: AlarmScheduler
    @Inject lateinit var snoozeStore: SnoozeStore
    @Inject lateinit var broadcastAlarmScheduler: com.nemuria.miya.util.BroadcastAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        when (routeFor(intent.action)) {
            Route.IGNORE -> return
            Route.SYNC_BROADCAST_ONLY -> {
                syncBroadcastOnly()
                return
            }
            Route.RESTORE_ALL -> Unit
        }

        Log.d("MiyaAlarm", "Boot completed — 활성 알람 재등록 시작")

        // BroadcastReceiver에서 coroutine 사용 시 goAsync() 패턴 필요
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                // 알람을 다시 잡는 과정에서 미뤄둔 기록이 지워진다(시각이 바뀌었을 수
                // 있어 schedule이 정리한다). 그 전에 먼저 손에 들고 시작한다.
                val pendingSnoozes = snoozeStore.all()

                val enabledAlarms = alarmRepository.getEnabledAlarms()
                enabledAlarms.forEach { alarm ->
                    if (alarmScheduler.schedule(alarm)) {
                        Log.d("MiyaAlarm", "알람 재등록: ID=${alarm.id}, 시간=${alarm.time}")
                    } else {
                        // 기기가 꺼져 있는 사이 시각이 지난 일회성 알람. 다시 울릴 일이
                        // 없으니 목록에도 꺼진 것으로 보여야 한다.
                        alarmRepository.updateAlarm(alarm.copy(isEnabled = false))
                        Log.d("MiyaAlarm", "지난 일회성 알람 정리: ID=${alarm.id}")
                    }
                }
                Log.d("MiyaAlarm", "총 ${enabledAlarms.size}개 알람 재등록 완료")

                restoreSnoozes(pendingSnoozes)

                broadcastAlarmScheduler.sync()
                Log.d("MiyaAlarm", "방송 알람 재동기화 완료")
            } finally {
                pendingResult.finish()
            }
        }
    }

    /**
     * 앱 업데이트 직후. AlarmManager 알람은 업데이트로 사라지지 않으므로 사용자 알람과
     * 미뤄둔 알람은 건드리지 않고, 방송 알림 구독과 옛 정각 예약 정리만 맞춘다.
     */
    private fun syncBroadcastOnly() {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                broadcastAlarmScheduler.sync()
                Log.d("MiyaAlarm", "업데이트 직후 방송 알람 동기화 완료")
            } catch (e: Exception) {
                Log.w("MiyaAlarm", "업데이트 직후 방송 알람 동기화 실패", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /**
     * 미뤄둔 알람을 다시 예약한다.
     *
     * 부팅에 걸린 시간만큼 늦어져 있을 수 있다. 얼마 안 지났으면 지금 울리고,
     * 한참 지났으면 버린다([SnoozeRestore]). 알람이 그새 꺼졌거나 지워졌으면
     * 미뤄둔 것도 따라 없어진다.
     */
    private suspend fun restoreSnoozes(pendingSnoozes: List<PendingSnooze>) {
        val now = System.currentTimeMillis()
        pendingSnoozes.forEach { snooze ->
            val alarm = alarmRepository.getAlarmById(snooze.alarmId)
            if (alarm == null || !alarm.isEnabled) {
                snoozeStore.remove(snooze.alarmId)
                Log.d("MiyaAlarm", "미뤄둔 알람 정리 (알람 없음/꺼짐): ID=${snooze.alarmId}")
                return@forEach
            }

            val triggerAt = SnoozeRestore.triggerAfterBoot(snooze, now)
            if (triggerAt == null) {
                snoozeStore.remove(snooze.alarmId)
                Log.d("MiyaAlarm", "미뤄둔 알람 정리 (너무 늦음): ID=${snooze.alarmId}")
                return@forEach
            }

            alarmScheduler.scheduleSnooze(
                alarmId = snooze.alarmId,
                triggerAtMillis = triggerAt,
                voiceId = snooze.voiceId,
                title = snooze.title,
                snoozeUsedCount = snooze.usedCount,
            )
            Log.d("MiyaAlarm", "미뤄둔 알람 재등록: ID=${snooze.alarmId}, ${snooze.usedCount}회차")
        }
    }

    /** 받은 인텐트 액션에 따라 할 일. */
    enum class Route { RESTORE_ALL, SYNC_BROADCAST_ONLY, IGNORE }

    companion object {
        fun routeFor(action: String?): Route = when (action) {
            Intent.ACTION_BOOT_COMPLETED -> Route.RESTORE_ALL
            Intent.ACTION_MY_PACKAGE_REPLACED -> Route.SYNC_BROADCAST_ONLY
            else -> Route.IGNORE
        }
    }
}
