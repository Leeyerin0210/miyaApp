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

            /** 지금까지 몇 번 미뤘는지. 스누즈로 예약된 알람에만 실린다. */
            const val EXTRA_SNOOZE_COUNT = "SNOOZE_COUNT"

            /**
             * 스누즈 예약이 쓰는 requestCode 대역.
             *
             * 알람 id를 그대로 쓰면 반복 알람의 다음 회차 예약을 덮어써서, 미룬 알람이
             * 울린 뒤 내일 알람이 사라진다. 대역을 갈라 둘이 공존하게 한다.
             */
            const val SNOOZE_REQUEST_OFFSET = 500_000
        }

        /** 알람 시계 UI가 가리킬 화면. 예약마다 같은 것을 쓴다. */
        private fun showPendingIntent(): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, com.nemuria.miya.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /**
         * 미룬 알람을 예약한다.
         *
         * [alarmId]는 원래 알람의 id 그대로다. 수신 쪽이 이 id로 영상과 반복 정보를
         * 찾기 때문이다. PendingIntent만 다른 대역의 requestCode를 쓴다.
         */
        fun scheduleSnooze(
            alarmId: Int,
            triggerAtMillis: Long,
            voiceId: String,
            title: String,
            snoozeUsedCount: Int,
        ) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("ALARM_ID", alarmId)
                putExtra("ALARM_VOICE", voiceId)
                putExtra("ALARM_TITLE", title)
                putExtra("IS_BROADCAST", false)
                putExtra(EXTRA_SNOOZE_COUNT, snoozeUsedCount)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                SNOOZE_REQUEST_OFFSET + alarmId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent()),
                pendingIntent,
            )
        }

        /** 알람을 껐을 때 미뤄둔 예약도 같이 지운다. 남아 있으면 끈 알람이 다시 울린다. */
        fun cancelSnooze(alarmId: Int) {
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                SNOOZE_REQUEST_OFFSET + alarmId,
                Intent(context, AlarmReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.cancel(pendingIntent)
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

            val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent())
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
            cancelSnooze(alarm.id)
        }
    }
