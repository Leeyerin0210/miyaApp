package com.nemuria.miya.ui.schedule

import com.nemuria.miya.domain.model.StreamSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class DayRowsTest {

    private val monday = LocalDate.of(2026, 12, 7)

    private fun schedule(id: String, date: LocalDate, time: LocalTime? = LocalTime.of(20, 0)) =
        StreamSchedule(id = id, date = date, startTime = time, title = id)

    @Test
    fun `방송 없는 날도 하루에 한 줄씩 만든다`() {
        val rows = buildDayRows(monday, 14, emptyMap())

        assertEquals(14, rows.size)
        assertEquals((0L until 14L).map { monday.plusDays(it) }, rows.map { it.date })
        assertTrue(rows.all { it.schedules.isEmpty() })
    }

    @Test
    fun `이어진 빈 날을 한 줄로 접지 않는다`() {
        // 월요일에만 방송이 있고 화~일은 비어 있다. 예전에는 화~일이 한 줄로 접혔다.
        val onMonday = schedule("mon", monday)
        val rows = buildDayRows(monday, 7, mapOf(monday to listOf(onMonday)))

        assertEquals(7, rows.size)
        assertEquals(listOf(onMonday), rows.first().schedules)
        assertTrue(rows.drop(1).all { it.schedules.isEmpty() })
    }

    @Test
    fun `그날의 일정은 그날 줄에 다 붙는다`() {
        val wednesday = monday.plusDays(2)
        val evening = schedule("evening", wednesday)
        val hiatus = schedule("hiatus", wednesday, time = null)
        val rows = buildDayRows(monday, 7, mapOf(wednesday to listOf(evening, hiatus)))

        assertEquals(listOf(evening, hiatus), rows[2].schedules)
        assertEquals(1, rows.count { it.schedules.isNotEmpty() })
    }

    @Test
    fun `일정이 들어와도 줄 수와 날짜 위치는 그대로다`() {
        // 불러오기 전(빈 목록)과 뒤의 줄 수가 같아야 오늘로 맞춘 스크롤 위치가 어긋나지 않는다.
        val today = monday.plusDays(4)
        val before = buildDayRows(monday, 21, emptyMap())
        val after = buildDayRows(monday, 21, mapOf(today to listOf(schedule("t", today))))

        assertEquals(before.size, after.size)
        assertEquals(
            before.indexOfFirst { it.date == today },
            after.indexOfFirst { it.date == today },
        )
    }
}
