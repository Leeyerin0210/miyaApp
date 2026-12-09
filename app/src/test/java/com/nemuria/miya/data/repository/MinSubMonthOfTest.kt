package com.nemuria.miya.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class MinSubMonthOfTest {
    @Test fun `Long과 Double을 읽는다`() {
        assertEquals(3, minSubMonthOf(3L))
        assertEquals(3, minSubMonthOf(3.0))
    }

    @Test fun `없거나 음수거나 숫자가 아니면 0이다`() {
        assertEquals(0, minSubMonthOf(null))
        assertEquals(0, minSubMonthOf(-2L))
        assertEquals(0, minSubMonthOf("3"))
    }
}
