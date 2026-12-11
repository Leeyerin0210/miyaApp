package com.nemuria.miya.ui.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class AlarmTimeFormatTest {
    @Test fun `오후는 PM 12시간제`() {
        assertEquals(AlarmTimeText("PM", "09:28"), alarmTimeText(LocalTime.of(21, 28)))
    }

    @Test fun `오전은 AM`() {
        assertEquals(AlarmTimeText("AM", "08:50"), alarmTimeText(LocalTime.of(8, 50)))
    }

    @Test fun `자정은 AM 12시, 정오는 PM 12시`() {
        assertEquals(AlarmTimeText("AM", "12:00"), alarmTimeText(LocalTime.MIDNIGHT))
        assertEquals(AlarmTimeText("PM", "12:05"), alarmTimeText(LocalTime.of(12, 5)))
    }

    @Test fun `문장 안에서는 AM_PM과 시각을 붙여 쓴다`() {
        assertEquals("PM 09:28", alarmTimeText(LocalTime.of(21, 28)).toString())
    }
}
