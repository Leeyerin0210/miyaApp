package com.nemuria.miya.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.receiver.AlarmReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        companion object {
            const val ACTION_BROADCAST_ALARM = "com.nemuria.miya.BROADCAST_ALARM"
        }

        /**
         * 특정 시각에 AlarmReceiver를 향한 정확 알람을 예약한다.
         * 유저 알람과 방송 알람은 Intent action으로 네임스페이스가 분리된다.
         */
        fun scheduleExact(
            requestCode: Int,
            triggerAtMillis: Long,
            voiceId: String,
            title: String,
            isBroadcast: Boolean,
        ) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                if (isBroadcast) action = ACTION_BROADCAST_ALARM
                putExtra("ALARM_ID", requestCode)
                putExtra("ALARM_VOICE", voiceId)
                putExtra("ALARM_TITLE", title)
                putExtra("IS_BROADCAST", isBroadcast)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val showIntent = Intent(context, com.nemuria.miya.MainActivity::class.java)
            val showPendingIntent = PendingIntent.getActivity(
                context,
                0,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent)
            alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
        }

        fun cancelExact(requestCode: Int, isBroadcast: Boolean) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                if (isBroadcast) action = ACTION_BROADCAST_ALARM
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.cancel(pendingIntent)
        }

        fun schedule(alarm: MiyaAlarm) {
            if (!alarm.isEnabled) {
                cancel(alarm)
                return
            }

            val now = LocalDateTime.now()
            var scheduledTime = LocalDateTime.of(now.toLocalDate(), alarm.time)

            if (alarm.date != null) {
                scheduledTime = LocalDateTime.of(alarm.date, alarm.time)
                if (scheduledTime.isBefore(now)) {
                    return
                }
            } else if (alarm.repeatDays.isNotEmpty()) {
                var nextTime = scheduledTime
                while (nextTime.isBefore(now) || !alarm.repeatDays.contains(nextTime.dayOfWeek)) {
                    nextTime = nextTime.plusDays(1)
                }
                scheduledTime = nextTime
            } else {
                if (scheduledTime.isBefore(now)) {
                    scheduledTime = scheduledTime.plusDays(1)
                }
            }

            val timeInMillis = scheduledTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            scheduleExact(
                requestCode = alarm.id,
                triggerAtMillis = timeInMillis,
                voiceId = alarm.voiceId,
                title = alarm.title ?: "",
                isBroadcast = false,
            )
        }

        fun cancel(alarm: MiyaAlarm) {
            cancelExact(requestCode = alarm.id, isBroadcast = false)
        }
    }
