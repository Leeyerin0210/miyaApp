package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnoozeRestoreTest {

    private val now = 1_000_000_000_000L

    private fun snooze(triggerAtMillis: Long) = PendingSnooze(
        alarmId = 1,
        triggerAtMillis = triggerAtMillis,
        voiceId = "miya",
        title = "기상",
        usedCount = 1,
    )

    @Test
    fun `아직 안 온 시각은 그대로 다시 잡는다`() {
        val at = now + 3 * 60_000L
        assertEquals(at, SnoozeRestore.triggerAfterBoot(snooze(at), now))
    }

    @Test
    fun `부팅하는 사이 지나갔으면 지금 울린다`() {
        // 미룬 시각이 2분 전. 재부팅에 걸린 시간만큼 늦은 것이라 깨워야 한다.
        val at = now - 2 * 60_000L
        assertEquals(now, SnoozeRestore.triggerAfterBoot(snooze(at), now))
    }

    @Test
    fun `한참 지난 것은 버린다`() {
        // 기기가 밤새 꺼져 있었다. 이제 와서 울리면 뜬금없다.
        val at = now - 6 * 60 * 60_000L
        assertNull(SnoozeRestore.triggerAfterBoot(snooze(at), now))
    }

    @Test
    fun `유예 경계에서는 아직 울린다`() {
        val at = now - SnoozeRestore.LATE_GRACE_MILLIS
        assertEquals(now, SnoozeRestore.triggerAfterBoot(snooze(at), now))
    }

    @Test
    fun `유예를 한 칸 넘기면 버린다`() {
        val at = now - SnoozeRestore.LATE_GRACE_MILLIS - 1
        assertNull(SnoozeRestore.triggerAfterBoot(snooze(at), now))
    }
}
