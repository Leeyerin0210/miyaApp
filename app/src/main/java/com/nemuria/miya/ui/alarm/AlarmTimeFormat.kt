package com.nemuria.miya.ui.alarm

import java.time.LocalTime

/**
 * 알람 시각을 편집 휠과 같은 12시간제로 나눈다. 21:28 → ("PM", "09:28").
 *
 * 목록은 24시간제, 편집 휠은 AM/PM이라 같은 알람이 화면마다 다르게 보였다.
 * 알람 시각을 보여 주는 곳은 이걸 써서 휠과 표기를 맞춘다.
 */
data class AlarmTimeText(val amPm: String, val clock: String) {
    override fun toString(): String = "$amPm $clock"
}

fun alarmTimeText(time: LocalTime): AlarmTimeText {
    val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
    return AlarmTimeText(
        amPm = if (time.hour >= 12) "PM" else "AM",
        clock = "%02d:%02d".format(hour12, time.minute),
    )
}
