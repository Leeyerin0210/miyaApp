package com.nemuria.miya.domain.model

data class BroadcastAlarmSettings(
    val enabled: Boolean = false,
    val voiceId: String = "",
)

data class DndWindow(
    val dayOfWeek: Int, // 1=월 .. 7=일
    val enabled: Boolean = false,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
)
