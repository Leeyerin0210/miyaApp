package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnoozePolicyTest {

    private val now = 1_000_000L
    private val settings = AppSettings(snoozeMinutes = 5, snoozeCount = 3)

    @Test
    fun `한 번도 안 미뤘으면 설정한 횟수만큼 남는다`() {
        assertEquals(3, SnoozePolicy.remaining(settings, usedCount = 0))
    }

    @Test
    fun `미룰 때마다 남은 횟수가 준다`() {
        assertEquals(2, SnoozePolicy.remaining(settings, usedCount = 1))
        assertEquals(1, SnoozePolicy.remaining(settings, usedCount = 2))
        assertEquals(0, SnoozePolicy.remaining(settings, usedCount = 3))
    }

    @Test
    fun `횟수를 다 쓰면 더는 미룰 수 없다`() {
        assertTrue(SnoozePolicy.canSnooze(settings, usedCount = 2))
        assertFalse(SnoozePolicy.canSnooze(settings, usedCount = 3))
    }

    @Test
    fun `저장된 횟수를 넘겨도 음수가 나오지 않는다`() {
        // 설정에서 횟수를 줄이면 이미 쓴 횟수가 더 클 수 있다.
        assertEquals(0, SnoozePolicy.remaining(settings, usedCount = 10))
        assertFalse(SnoozePolicy.canSnooze(settings, usedCount = 10))
    }

    @Test
    fun `스누즈를 끄면 아예 미룰 수 없다`() {
        val off = settings.copy(snoozeMinutes = 0)
        assertEquals(0, SnoozePolicy.remaining(off, usedCount = 0))
        assertFalse(SnoozePolicy.canSnooze(off, usedCount = 0))
        assertNull(SnoozePolicy.plan(off, usedCount = 0, nowMillis = now))
    }

    @Test
    fun `미루면 설정한 분만큼 뒤로 잡히고 쓴 횟수가 하나 는다`() {
        val plan = SnoozePolicy.plan(settings, usedCount = 0, nowMillis = now)!!
        assertEquals(now + 5 * 60_000L, plan.triggerAtMillis)
        assertEquals(1, plan.nextUsedCount)
    }

    @Test
    fun `마지막 한 번도 정상으로 잡힌다`() {
        val plan = SnoozePolicy.plan(settings, usedCount = 2, nowMillis = now)!!
        assertEquals(3, plan.nextUsedCount)
    }

    @Test
    fun `횟수를 다 썼으면 계획이 나오지 않는다`() {
        assertNull(SnoozePolicy.plan(settings, usedCount = 3, nowMillis = now))
    }
}
