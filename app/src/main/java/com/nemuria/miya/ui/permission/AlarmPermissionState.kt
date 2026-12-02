package com.nemuria.miya.ui.permission

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * 알람이 제때 울리는 데 필요한 권한 세 가지의 현재 상태.
 *
 * 프레임워크를 읽는 부분은 [readAlarmPermissionState]에만 두고, 판정은 순수 로직으로
 * 남겨 단위 테스트가 가능하게 한다.
 */
data class AlarmPermissionState(
    /** 알람 울림 시 포그라운드 서비스 알림 표시 (API 33+) */
    val notification: Boolean,
    /** 지정한 시각에 정확히 실행 (API 31+) */
    val exactAlarm: Boolean,
    /** 잠금화면 위 알람 화면 표시 (API 34+) */
    val fullScreenIntent: Boolean,
) {
    val allGranted: Boolean get() = notification && exactAlarm && fullScreenIntent
}

/**
 * 권한 게이트를 띄워야 하는가.
 *
 * 예전에는 로그인·이메일 화면을 예외로 뒀다. 앱을 알기 전에 권한부터 요구하면
 * 거부율만 올라가기 때문이었다. 로그인이 없어진 뒤로 그 예외는 가리킬 화면이
 * 없어졌으므로, 지금은 권한 상태 하나로만 정해진다.
 *
 * 첫 실행에 "앱을 알기 전"을 덮는 일은 세션 게이트(`ui/auth/SignInGate.kt`)가
 * 맡는다. 그쪽이 더 위에 그려져 권한 게이트보다 먼저 보인다.
 */
fun shouldShowPermissionGate(state: AlarmPermissionState): Boolean = !state.allGranted

/**
 * 프레임워크에서 현재 권한 상태를 읽는다.
 *
 * 각 권한이 도입되기 전 버전에서는 항상 허용된 것으로 취급한다.
 */
fun readAlarmPermissionState(context: Context): AlarmPermissionState {
    val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    val fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.canUseFullScreenIntent()
    } else {
        true
    }

    return AlarmPermissionState(notification, exactAlarm, fullScreenIntent)
}

/** 알람 동작에 필요한 권한이 모두 허용됐는지 확인. */
fun hasAllAlarmPermissions(context: Context): Boolean =
    readAlarmPermissionState(context).allGranted
