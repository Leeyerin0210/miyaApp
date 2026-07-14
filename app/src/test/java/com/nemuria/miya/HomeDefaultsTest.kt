package com.nemuria.miya

import com.nemuria.miya.domain.model.StreamSchedule
import com.nemuria.miya.ui.home.HomeDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class HomeDefaultsTest {

    private fun schedule(id: String, date: LocalDate, time: LocalTime) =
        StreamSchedule(id = id, date = date, startTime = time, title = "방송 $id")

    @Test
    fun `selectNextBroadcast는 미래 방송 중 가장 가까운 것을 고른다`() {
        val now = LocalDateTime.of(2026, 7, 14, 19, 0)
        val schedules = listOf(
            schedule("past", LocalDate.of(2026, 7, 14), LocalTime.of(18, 0)),
            schedule("tonight", LocalDate.of(2026, 7, 14), LocalTime.of(20, 0)),
            schedule("tomorrow", LocalDate.of(2026, 7, 15), LocalTime.of(20, 0)),
        )

        assertEquals("tonight", HomeDefaults.selectNextBroadcast(schedules, now)?.id)
    }

    @Test
    fun `selectNextBroadcast는 시작 시각이 지난 방송을 제외한다`() {
        val now = LocalDateTime.of(2026, 7, 14, 20, 0)
        val schedules = listOf(
            schedule("exact", LocalDate.of(2026, 7, 14), LocalTime.of(20, 0)),
        )

        // 정확히 시작 시각인 방송은 이미 시작한 것으로 본다
        assertNull(HomeDefaults.selectNextBroadcast(schedules, now))
    }

    @Test
    fun `selectNextBroadcast는 방송이 없으면 null`() {
        assertNull(HomeDefaults.selectNextBroadcast(emptyList(), LocalDateTime.of(2026, 7, 14, 12, 0)))
    }

    @Test
    fun `quoteFor는 날짜 기준으로 로테이션한다`() {
        val day1 = LocalDate.of(2026, 1, 1) // dayOfYear = 1
        val day8 = LocalDate.of(2026, 1, 8) // dayOfYear = 8 (7개 목록에서 한 바퀴)

        assertEquals(HomeDefaults.QUOTES[1 % HomeDefaults.QUOTES.size], HomeDefaults.quoteFor(day1))
        assertEquals(HomeDefaults.quoteFor(day1), HomeDefaults.quoteFor(day8))
    }
}
