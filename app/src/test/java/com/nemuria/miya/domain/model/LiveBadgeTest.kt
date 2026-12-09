package com.nemuria.miya.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveBadgeTest {
    private val now = 1_000_000_000L

    @Test
    fun `OPEN이고 신선하면 LIVE`() {
        assertTrue(LiveBadge.isLive(LiveSnapshot("OPEN", now - 60_000L), now))
    }

    @Test
    fun `CLOSE면 아님`() {
        assertFalse(LiveBadge.isLive(LiveSnapshot("CLOSE", now), now))
    }

    @Test
    fun `null이면 아님`() {
        assertFalse(LiveBadge.isLive(null, now))
    }

    @Test
    fun `5분 넘게 갱신 안 되면 아님`() {
        assertFalse(LiveBadge.isLive(LiveSnapshot("OPEN", now - LiveBadge.STALE_MILLIS - 1), now))
    }

    @Test
    fun `정확히 5분은 LIVE`() {
        assertTrue(LiveBadge.isLive(LiveSnapshot("OPEN", now - LiveBadge.STALE_MILLIS), now))
    }
}
