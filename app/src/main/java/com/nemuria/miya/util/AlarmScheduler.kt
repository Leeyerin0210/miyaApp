package com.nemuria.miya.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.nemuria.miya.data.local.SnoozeStore
import com.nemuria.miya.domain.model.AlarmTimes
import com.nemuria.miya.domain.model.MiyaAlarm
import com.nemuria.miya.domain.model.PendingSnooze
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
        private val snoozeStore: SnoozeStore,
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
            // AlarmManager의 예약은 재부팅하면 사라진다. BootReceiver가 되살릴 수
            // 있도록 같은 내용을 기기에도 남긴다.
            snoozeStore.put(
                PendingSnooze(
                    alarmId = alarmId,
                    triggerAtMillis = triggerAtMillis,
                    voiceId = voiceId,
                    title = title,
                    usedCount = snoozeUsedCount,
                ),
            )
        }

        /** 알람을 껐을 때 미뤄둔 예약도 같이 지운다. 남아 있으면 끈 알람이 다시 울린다. */
        fun cancelSnooze(alarmId: Int) {
            snoozeStore.remove(alarmId)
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

        /**
         * 알람을 다음 회차에 예약한다.
         *
         * @return 실제로 예약했으면 true. 꺼져 있거나 이미 지난 일회성 알람이면 false다.
         *   목록의 스위치가 "켜짐"인데 예약은 없는 상태로 갈리지 않게, 호출자가 이
         *   값을 보고 저장할 상태를 정한다.
         */
        fun schedule(alarm: MiyaAlarm): Boolean {
            if (!alarm.isEnabled) {
                cancel(alarm)
                return false
            }

            // 지난 일회성 알람. 예전 예약이 남아 있으면 시각을 바꿔 저장한 뒤에도
            // 옛 시각에 울리므로 여기서 지운다.
            val scheduledTime = AlarmTimes.nextTrigger(alarm, LocalDateTime.now())
                ?: run {
                    cancel(alarm)
                    return false
                }

            // 시각이 바뀌었을 수 있다. 미뤄둔 예약은 더 이상 이 알람의 것이 아니다.
            cancelSnooze(alarm.id)

            val timeInMillis = scheduledTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            scheduleExact(
                requestCode = alarm.id,
                triggerAtMillis = timeInMillis,
                voiceId = alarm.voiceId,
                title = alarm.title ?: "",
                isBroadcast = false,
            )
            return true
        }

        fun cancel(alarm: MiyaAlarm) {
            cancelExact(requestCode = alarm.id, isBroadcast = false)
            cancelSnooze(alarm.id)
        }
    }
