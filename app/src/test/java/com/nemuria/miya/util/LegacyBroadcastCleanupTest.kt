package com.nemuria.miya.util

import org.junit.Assert.assertEquals
import org.junit.Test

class LegacyBroadcastCleanupTest {
    @Test
    fun `남은 정각 예약을 모두 취소한다`() {
        val cancelled = mutableListOf<Int>()
        var cleared = 0
        val cleanup = LegacyBroadcastCleanup(
            readIds = { setOf("a", "b") },
            clearIds = { cleared++ },
            cancel = { cancelled += it },
        )

        assertEquals(2, cleanup.run())
        assertEquals(setOf("a".hashCode(), "b".hashCode()), cancelled.toSet())
        assertEquals(1, cleared)
    }

    @Test
    fun `두 번째 실행은 아무것도 안 한다`() {
        var cancelCount = 0
        val cleanup = LegacyBroadcastCleanup(
            readIds = { emptySet() },
            clearIds = {},
            cancel = { cancelCount++ },
        )

        assertEquals(0, cleanup.run())
        assertEquals(0, cancelCount)
    }
}
