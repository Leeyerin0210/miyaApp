package com.nemuria.miya.domain.model

/**
 * 앱 전역 설정. 설정 화면이 읽고 쓰는 값들이다.
 *
 * [darkMode]만 null을 허용한다. "아직 유저가 정하지 않았다"와 "밝게로 정했다"를
 * 구분해야 시스템 설정을 따르는 지금 동작을 유지할 수 있다.
 */
data class AppSettings(
    val snoozeMinutes: Int = 5,
    val snoozeCount: Int = 3,
    val alarmVolume: Int = 80,
    val vibrate: Boolean = true,
    val autoStopMinutes: Int = 10,
    val defaultVoiceId: String = "",
    val darkMode: Boolean? = null,
    val analyticsEnabled: Boolean = true,
    /** 받아 둔 영상을 얼마까지 들고 있을지(MB). 0이면 제한 없이 쌓아 둔다. */
    val videoLimitMb: Int = 300,
) {
    /**
     * 알람 볼륨(0~100)을 재생 배율(0~1)로 옮긴 값.
     *
     * 목소리 알람과 영상 알람이 함께 쓴다. 한쪽에만 적용하면 같은 설정인데
     * 알람 종류에 따라 소리 크기가 달라진다.
     */
    val volumeScale: Float
        get() = alarmVolume.coerceIn(0, 100) / 100f

    /** 스누즈 요약 문구. 설정 목록 오른쪽에 그대로 쓴다. */
    val snoozeSummary: String
        get() = if (snoozeMinutes <= 0) "사용 안 함" else "${snoozeMinutes}분, ${snoozeCount}회"

    val autoStopSummary: String
        get() = if (autoStopMinutes <= 0) "사용 안 함" else "${autoStopMinutes}분"

    val videoLimitSummary: String
        get() = if (videoLimitMb <= 0) "제한 없음" else "${videoLimitMb}MB"
}

/** 스누즈 간격 선택지(분). 0은 사용 안 함. */
val SnoozeMinuteOptions = listOf(0, 5, 10, 15, 30)

/** 스누즈 반복 횟수 선택지. */
val SnoozeCountOptions = listOf(1, 3, 5, 10)

/** 자동 종료 선택지(분). 0은 끌 때까지 계속 울린다. */
val AutoStopMinuteOptions = listOf(0, 1, 5, 10, 30)
