package com.nemuria.miya.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nemuria.miya.R
import com.nemuria.miya.ui.chzzkChannelIntent

/** 방송 시작을 알람 화면 없이 일반 알림으로 알린다. */
object LiveNotifier {
    const val CHANNEL_ID = "live_start"
    private const val NOTIFICATION_ID = 900_002

    fun show(context: Context, title: String) {
        // 알림 권한이 없으면 조용히 넘어간다. 권한은 앱의 권한 안내 화면이 받는다.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "방송 시작 알림", NotificationManager.IMPORTANCE_HIGH),
        )
        val tap = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            chzzkChannelIntent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle("미야 방송이 시작됐어요")
            .setContentText(title)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
