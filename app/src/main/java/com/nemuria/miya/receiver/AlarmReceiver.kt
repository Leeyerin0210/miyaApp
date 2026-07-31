package com.nemuria.miya.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import com.nemuria.miya.service.AlarmService
import com.nemuria.miya.util.AlarmScheduler
import com.nemuria.miya.util.DndChecker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var alarmRepository: AlarmRepository
    @Inject lateinit var broadcastSettingsRepository: BroadcastSettingsRepository
    @Inject lateinit var alarmScheduler: AlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        val voiceId = intent.getStringExtra(AlarmService.EXTRA_ALARM_VOICE) ?: "default"
        val alarmTitle = intent.getStringExtra(AlarmService.EXTRA_ALARM_TITLE) ?: ""
        val isBroadcast = intent.getBooleanExtra("IS_BROADCAST", false)
        // 미뤄서 울린 알람이면 몇 번째인지 실려 온다. 0이면 원래 시각에 처음 울린 것이다.
        val snoozeUsedCount = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0)

        Log.d(
            "MiyaAlarm",
            "Alarm Received: ID=$alarmId, Voice=$voiceId, isBroadcast=$isBroadcast, snooze=$snoozeUsedCount",
        )

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                if (isBroadcast) {
                    val settings = broadcastSettingsRepository.getSettings().first()
                    if (!settings.enabled) {
                        Log.d("MiyaAlarm", "방송 알람 스킵 (방송 알림 비활성): ID=$alarmId")
                        return@launch
                    }
                    val windows = broadcastSettingsRepository.getDndWindows().first()
                    if (DndChecker.isBlocked(LocalDateTime.now(), windows)) {
                        Log.d("MiyaAlarm", "방송 알람 스킵 (방해금지 시간): ID=$alarmId")
                        return@launch
                    }
                    // 방송 알람은 영상을 쓰지 않는다.
                    startAlarmService(context, alarmId, alarmTitle, voiceId, videoId = null, snoozeUsedCount = 0)
                } else {
                    // 영상 알람 여부는 저장된 알람에서 읽는다.
                    // 예약 인텐트에 싣지 않으므로 AlarmScheduler를 건드릴 필요가 없다.
                    val videoId = alarmRepository.getAlarmById(alarmId)?.videoId
                    startAlarmService(context, alarmId, alarmTitle, voiceId, videoId, snoozeUsedCount)
                    // 미뤄서 울린 것이면 다음 회차는 원래 시각에 이미 잡혀 있다.
                    if (snoozeUsedCount == 0) rescheduleIfRepeating(alarmId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun startAlarmService(
        context: Context,
        alarmId: Int,
        title: String,
        voiceId: String,
        videoId: String?,
        snoozeUsedCount: Int,
    ) {
        // 안드로이드 10 이상부터 화면이 꺼진 Background 상황에서 Receiver가
        // startActivity를 강제 호출하면 보안제약에 걸려 무시되거나 에러(BAL 제약)가 납니다.
        // 대신 AlarmService를 Foreground로 시작하고, 그 안에서 FullScreenIntent를 갖는
        // Notification을 시스템에 띄우도록(AlarmService 내부 구현) 이관합니다!
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra(AlarmService.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmService.EXTRA_ALARM_TITLE, title)
            putExtra(AlarmService.EXTRA_ALARM_VOICE, voiceId)
            putExtra(AlarmService.EXTRA_ALARM_VIDEO, videoId)
            putExtra(AlarmService.EXTRA_SNOOZE_COUNT, snoozeUsedCount)
        }
        context.startForegroundService(serviceIntent)
    }

    /** 반복요일 유저 알람이 발동한 뒤, 다음 해당 요일로 재예약한다(버그 수정: 기존엔 1회만 울리고 끝났음). */
    private suspend fun rescheduleIfRepeating(alarmId: Int) {
        val alarm = alarmRepository.getAlarmById(alarmId) ?: return
        if (!alarm.isEnabled || alarm.repeatDays.isEmpty()) return

        var nextTime = LocalDateTime.of(LocalDateTime.now().toLocalDate(), alarm.time).plusDays(1)
        while (!alarm.repeatDays.contains(nextTime.dayOfWeek)) {
            nextTime = nextTime.plusDays(1)
        }
        val triggerAtMillis = nextTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarmScheduler.scheduleExact(
            requestCode = alarm.id,
            triggerAtMillis = triggerAtMillis,
            voiceId = alarm.voiceId,
            title = alarm.title ?: "",
            isBroadcast = false,
        )
        Log.d("MiyaAlarm", "반복 알람 재예약: ID=$alarmId, 다음=$nextTime")
    }
}
