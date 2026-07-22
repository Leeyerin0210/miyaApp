package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAlarmLimitsTest {

    @Test
    fun `상한은 30초 20MB다`() {
        assertEquals(30, VideoAlarmLimits.MAX_DURATION_SEC)
        assertEquals(20L * 1024 * 1024, VideoAlarmLimits.MAX_BYTES)
    }

    @Test
    fun `상한 이내면 통과한다`() {
        assertTrue(VideoAlarmLimits.isDurationAllowed(1))
        assertTrue(VideoAlarmLimits.isDurationAllowed(30))
        assertTrue(VideoAlarmLimits.isSizeAllowed(1))
        assertTrue(VideoAlarmLimits.isSizeAllowed(VideoAlarmLimits.MAX_BYTES))
    }

    @Test
    fun `상한을 넘으면 거부한다`() {
        assertFalse(VideoAlarmLimits.isDurationAllowed(31))
        assertFalse(VideoAlarmLimits.isSizeAllowed(VideoAlarmLimits.MAX_BYTES + 1))
    }

    @Test
    fun `길이가 0 이하면 거부한다`() {
        assertFalse(VideoAlarmLimits.isDurationAllowed(0))
        assertFalse(VideoAlarmLimits.isDurationAllowed(-1))
        assertFalse(VideoAlarmLimits.isSizeAllowed(0))
    }

    @Test
    fun `videoId가 있으면 영상 알람이다`() {
        val alarm = MiyaAlarm(videoId = "v1")
        assertTrue(alarm.isVideoAlarm)
    }

    @Test
    fun `videoId가 없으면 목소리 알람이다`() {
        assertFalse(MiyaAlarm().isVideoAlarm)
        assertFalse(MiyaAlarm(videoId = null).isVideoAlarm)
    }

    @Test
    fun `빈 문자열 videoId는 목소리 알람으로 취급한다`() {
        // Room에서 빈 문자열이 들어오는 경로를 방어한다.
        assertFalse(MiyaAlarm(videoId = "").isVideoAlarm)
    }
}
