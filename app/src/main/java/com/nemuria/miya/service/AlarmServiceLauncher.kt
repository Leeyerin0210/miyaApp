package com.nemuria.miya.service

import android.content.Context
import android.content.Intent

/** 방송 시작 푸시로 울리는 알람이 AlarmService에 넘기는 id. 유저 알람 id와 겹치지 않는 값이다. */
const val LIVE_ALARM_ID = 900_001

object AlarmServiceLauncher {
    fun start(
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
}
