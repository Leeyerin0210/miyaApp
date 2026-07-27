package com.nemuria.miya.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DDayCalculatorTest {

    private val today = LocalDate.of(2026, 7, 27)

    @Test
    fun `매년 반복이 아니면 저장된 날짜를 그대로 쓴다`() {
        val date = LocalDate.of(2026, 2, 10)
        assertEquals(date, DDayCalculator.nextOccurrence(date, repeatsYearly = false, today = today))
    }

    @Test
    fun `올해 아직 안 온 날은 올해가 다음 발생일이다`() {
        val date = LocalDate.of(2020, 9, 6)
        assertEquals(
            LocalDate.of(2026, 9, 6),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `올해 이미 지난 날은 내년이 다음 발생일이다`() {
        val date = LocalDate.of(2020, 2, 10)
        assertEquals(
            LocalDate.of(2027, 2, 10),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `오늘이 기념일이면 다음 발생일은 오늘이다`() {
        val date = LocalDate.of(2020, 7, 27)
        assertEquals(today, DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today))
    }

    @Test
    fun `당일에는 D-DAY다`() {
        // 예전에는 당일을 내년으로 넘겨서 정작 축하하는 날에 D-365가 떴다.
        assertEquals(0L, DDayCalculator.getDaysUntil(LocalDate.of(2020, 7, 27), today))
    }

    @Test
    fun `윤년 기념일은 평년에 2월 28일로 내려앉는다`() {
        val date = LocalDate.of(2020, 2, 29)
        assertEquals(
            LocalDate.of(2027, 2, 28),
            DDayCalculator.nextOccurrence(date, repeatsYearly = true, today = today),
        )
    }

    @Test
    fun `회차는 다음 발생 연도에서 기준 연도를 뺀 값이다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertEquals(2, DDayCalculator.occurrenceNumber(next, baseYear = 2024, repeatsYearly = true))
    }

    @Test
    fun `매년 반복이 아니면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2024, repeatsYearly = false))
    }

    @Test
    fun `기준 연도가 없으면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = null, repeatsYearly = true))
    }

    @Test
    fun `기준 연도가 다음 발생 연도 이상이면 회차가 없다`() {
        val next = LocalDate.of(2026, 9, 6)
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2026, repeatsYearly = true))
        assertNull(DDayCalculator.occurrenceNumber(next, baseYear = 2030, repeatsYearly = true))
    }

    @Test
    fun `토큰을 회차로 바꾼다`() {
        assertEquals(
            "미야의 2주년 기념일!",
            DDayCalculator.applyOccurrenceToken("미야의 {n}주년 기념일!", 2),
        )
    }

    @Test
    fun `토큰이 없으면 제목을 그대로 둔다`() {
        assertEquals("미야의 생일!", DDayCalculator.applyOccurrenceToken("미야의 생일!", 2))
        assertEquals("미야의 생일!", DDayCalculator.applyOccurrenceToken("미야의 생일!", null))
    }

    @Test
    fun `토큰이 여러 개면 전부 바꾼다`() {
        assertEquals("2주년 - 2번째", DDayCalculator.applyOccurrenceToken("{n}주년 - {n}번째", 2))
    }

    @Test
    fun `회차가 없으면 토큰을 지우고 공백을 정리한다`() {
        assertEquals("미야의 기념일!", DDayCalculator.applyOccurrenceToken("미야의 {n} 기념일!", null))
    }
}
