package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmTimesTest {

    // 2026-08-03은 월요일이다.
    private val monday = LocalDate.of(2026, 8, 3)
    private val sevenAm = LocalTime.of(7, 0)

    private fun alarm(
        time: LocalTime = sevenAm,
        repeatDays: Set<DayOfWeek> = emptySet(),
        date: LocalDate? = null,
    ) = MiyaAlarm(id = 1, time = time, repeatDays = repeatDays, date = date)

    @Test
    fun `날짜가 박힌 알람은 그 시각에 울린다`() {
        val next = AlarmTimes.nextTrigger(
            alarm(date = monday),
            now = LocalDateTime.of(monday, LocalTime.of(6, 0)),
        )
        assertEquals(LocalDateTime.of(monday, sevenAm), next)
    }

    @Test
    fun `지난 일회성 알람은 다시 울리지 않는다`() {
        val next = AlarmTimes.nextTrigger(
            alarm(date = monday),
            now = LocalDateTime.of(monday, LocalTime.of(7, 1)),
        )
        assertNull(next)
    }

    @Test
    fun `반복 알람은 오늘 시각이 남았으면 오늘 울린다`() {
        val next = AlarmTimes.nextTrigger(
            alarm(repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
            now = LocalDateTime.of(monday, LocalTime.of(6, 59)),
        )
        assertEquals(LocalDateTime.of(monday, sevenAm), next)
    }

    @Test
    fun `울린 직후에 다시 물으면 다음 반복 요일이 나온다`() {
        // 알람이 발동한 그 순간(월 07-00)에 재예약을 계산하는 상황.
        val next = AlarmTimes.nextTrigger(
            alarm(repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
            now = LocalDateTime.of(monday, sevenAm),
        )
        assertEquals(LocalDateTime.of(monday.plusDays(2), sevenAm), next)
    }

    @Test
    fun `한 요일만 반복하면 일주일 뒤로 잡힌다`() {
        val next = AlarmTimes.nextTrigger(
            alarm(repeatDays = setOf(DayOfWeek.MONDAY)),
            now = LocalDateTime.of(monday, sevenAm),
        )
        assertEquals(LocalDateTime.of(monday.plusDays(7), sevenAm), next)
    }

    @Test
    fun `자정을 넘겨 늦게 전달돼도 그날 회차를 건너뛰지 않는다`() {
        // 화요일 23-59 알람이 도즈 때문에 수요일 00-00-02에 전달된 상황.
        // 날짜만 보고 하루를 더하면 그 주 수요일 회차가 통째로 사라진다.
        val tuesday = monday.plusDays(1)
        val next = AlarmTimes.nextTrigger(
            alarm(
                time = LocalTime.of(23, 59),
                repeatDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY),
            ),
            now = LocalDateTime.of(tuesday.plusDays(1), LocalTime.of(0, 0, 2)),
        )
        assertEquals(LocalDateTime.of(monday.plusDays(2), LocalTime.of(23, 59)), next)
    }

    @Test
    fun `날짜도 반복도 없는 옛 알람은 시각이 지났으면 내일 울린다`() {
        val next = AlarmTimes.nextTrigger(
            alarm(),
            now = LocalDateTime.of(monday, LocalTime.of(7, 30)),
        )
        assertEquals(LocalDateTime.of(monday.plusDays(1), sevenAm), next)
    }

    @Test
    fun `매일 반복이면 언제 물어도 하루 안에 잡힌다`() {
        val everyday = DayOfWeek.entries.toSet()
        val next = AlarmTimes.nextTrigger(
            alarm(repeatDays = everyday),
            now = LocalDateTime.of(monday, sevenAm),
        )
        assertEquals(LocalDateTime.of(monday.plusDays(1), sevenAm), next)
    }

    @Test
    fun `지난 일회성 알람을 켜면 시각이 남았을 때 오늘로 옮긴다`() {
        val expired = alarm(date = monday.minusDays(3))
        val now = LocalDateTime.of(monday, LocalTime.of(6, 0))
        assertEquals(monday, AlarmTimes.reviveExpired(expired, now).date)
    }

    @Test
    fun `지난 일회성 알람을 켜면 시각이 지났을 때 내일로 옮긴다`() {
        val expired = alarm(date = monday.minusDays(3))
        val now = LocalDateTime.of(monday, LocalTime.of(8, 0))
        assertEquals(monday.plusDays(1), AlarmTimes.reviveExpired(expired, now).date)
    }

    @Test
    fun `딱 그 시각에 켜면 이미 지난 것으로 보고 내일로 옮긴다`() {
        val expired = alarm(date = monday.minusDays(1))
        val now = LocalDateTime.of(monday, sevenAm)
        assertEquals(monday.plusDays(1), AlarmTimes.reviveExpired(expired, now).date)
    }

    @Test
    fun `아직 울릴 날짜가 남은 알람은 그대로 둔다`() {
        val upcoming = alarm(date = monday.plusDays(2))
        val now = LocalDateTime.of(monday, LocalTime.of(8, 0))
        assertEquals(upcoming, AlarmTimes.reviveExpired(upcoming, now))
    }

    @Test
    fun `반복 알람과 날짜 없는 옛 알람은 건드리지 않는다`() {
        val now = LocalDateTime.of(monday, LocalTime.of(8, 0))
        val repeating = alarm(repeatDays = setOf(DayOfWeek.MONDAY))
        val legacy = alarm()
        assertEquals(repeating, AlarmTimes.reviveExpired(repeating, now))
        assertEquals(legacy, AlarmTimes.reviveExpired(legacy, now))
    }
}
