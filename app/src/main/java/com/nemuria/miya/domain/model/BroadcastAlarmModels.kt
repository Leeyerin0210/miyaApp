package com.nemuria.miya.domain.model

/** 편성표에 없는(게릴라) 방송 시작 푸시를 어떻게 울릴지. */
enum class GuerrillaMode {
    FULLSCREEN,
    NOTIFICATION,
    OFF,
    ;

    companion object {
        /** 저장된 문자열을 되살린다. 모르는 값이나 null은 [NOTIFICATION]. */
        fun fromStored(raw: String?): GuerrillaMode =
            entries.firstOrNull { it.name == raw } ?: NOTIFICATION
    }
}

data class BroadcastAlarmSettings(
    val enabled: Boolean = false,
    val voiceId: String = "",
    val guerrillaMode: GuerrillaMode = GuerrillaMode.NOTIFICATION,
)

data class DndWindow(
    val dayOfWeek: Int, // 1=월 .. 7=일
    val enabled: Boolean = false,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
)
