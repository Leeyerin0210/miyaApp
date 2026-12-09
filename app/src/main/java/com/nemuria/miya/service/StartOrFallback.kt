package com.nemuria.miya.service

import android.util.Log

/**
 * 알람 서비스를 띄우다 실패하면(API 31+에서 백그라운드 포그라운드 서비스 시작이
 * 막히는 경우 등) 일반 알림으로 대신 알린다. 예외가 FCM 수신부 밖으로 나가면
 * 앱이 죽고 푸시는 다시 오지 않아 알림마저 잃는다.
 */
internal inline fun startOrFallback(
    start: () -> Unit,
    fallback: () -> Unit,
    onError: (Exception) -> Unit = {
        // 예외 내용은 남기지 않고 종류만 남긴다.
        Log.w("MiyaLive", "알람 서비스 시작 실패, 알림으로 대신한다: ${it.javaClass.simpleName}")
    },
) {
    try {
        start()
    } catch (e: Exception) {
        onError(e)
        fallback()
    }
}
