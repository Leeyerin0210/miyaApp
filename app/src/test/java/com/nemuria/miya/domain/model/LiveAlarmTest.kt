package com.nemuria.miya.domain.model

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveAlarmTest {

    private val now = LocalDateTime.of(2026, 12, 9, 12, 0) // 수요일
    private val nowMillis = 10_000_000_000L
    private val enabled = BroadcastAlarmSettings(enabled = true, guerrillaMode = GuerrillaMode.NOTIFICATION)

    private fun msg(scheduled: Boolean = true, openedAt: Long = nowMillis, key: String = "k1") =
        LiveStartMessage(key, scheduled, "제목", openedAt)

    private fun decide(
        m: LiveStartMessage = msg(),
        last: String? = null,
        settings: BroadcastAlarmSettings = enabled,
        windows: List<DndWindow> = emptyList(),
    ) = LiveAlarmDecider.decide(m, last, settings, windows, now, nowMillis)

    private fun data(
        type: String = "live_start",
        scheduled: String = "true",
        openedAt: String = "123",
    ) = mapOf("type" to type, "liveKey" to "k1", "scheduled" to scheduled, "title" to "t", "openedAt" to openedAt)

    @Test
    fun `정상 데이터는 파싱된다`() {
        assertEquals(LiveStartMessage("k1", true, "t", 123L), LiveStartMessage.parse(data()))
    }

    @Test
    fun `type이 다르면 null`() {
        assertNull(LiveStartMessage.parse(data(type = "other")))
    }

    @Test
    fun `openedAt이 숫자가 아니면 null`() {
        assertNull(LiveStartMessage.parse(data(openedAt = "abc")))
    }

    @Test
    fun `필드가 없거나 liveKey가 비면 null`() {
        assertNull(LiveStartMessage.parse(data() - "title"))
        assertNull(LiveStartMessage.parse(data() + ("liveKey" to "")))
    }

    @Test
    fun `scheduled는 true일 때만 true`() {
        assertTrue(LiveStartMessage.parse(data(scheduled = "true"))!!.scheduled)
        assertFalse(LiveStartMessage.parse(data(scheduled = "false"))!!.scheduled)
        assertFalse(LiveStartMessage.parse(data(scheduled = "TRUE"))!!.scheduled)
        assertNotNull(LiveStartMessage.parse(data(scheduled = "x")))
    }

    @Test
    fun `편성표 방송은 풀스크린`() {
        val s = enabled.copy(guerrillaMode = GuerrillaMode.OFF)
        assertEquals(LiveAlarmAction.FULLSCREEN, decide(msg(scheduled = true), settings = s))
    }

    @Test
    fun `게릴라는 설정을 따른다`() {
        val g = msg(scheduled = false)
        assertEquals(LiveAlarmAction.FULLSCREEN, decide(g, settings = enabled.copy(guerrillaMode = GuerrillaMode.FULLSCREEN)))
        assertEquals(LiveAlarmAction.NOTIFICATION, decide(g, settings = enabled.copy(guerrillaMode = GuerrillaMode.NOTIFICATION)))
        assertEquals(LiveAlarmAction.IGNORE, decide(g, settings = enabled.copy(guerrillaMode = GuerrillaMode.OFF)))
    }

    @Test
    fun `10분 지난 메시지는 무시한다`() {
        val tenMin = LiveAlarmDecider.FRESHNESS_MILLIS
        assertEquals(LiveAlarmAction.FULLSCREEN, decide(msg(openedAt = nowMillis - tenMin)))
        assertEquals(LiveAlarmAction.IGNORE, decide(msg(openedAt = nowMillis - tenMin - 1)))
    }

    @Test
    fun `같은 liveKey는 한 번만`() {
        assertEquals(LiveAlarmAction.IGNORE, decide(last = "k1"))
        assertEquals(LiveAlarmAction.FULLSCREEN, decide(last = "other"))
    }

    @Test
    fun `알림이 꺼져 있으면 무시`() {
        assertEquals(LiveAlarmAction.IGNORE, decide(settings = enabled.copy(enabled = false)))
    }

    @Test
    fun `방해금지면 무시`() {
        val w = DndWindow(dayOfWeek = 3, enabled = true, startMinute = 11 * 60, endMinute = 13 * 60)
        assertEquals(LiveAlarmAction.IGNORE, decide(windows = listOf(w)))
    }
}
