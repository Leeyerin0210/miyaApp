package com.nemuria.miya.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoPlaybackWatchdogTest {

    @Test
    fun `제한 시간 안에 재생 보고가 없으면 폴백한다`() = runTest {
        var fallbacks = 0
        val watchdog = VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        watchdog.start()
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals("아직 폴백하면 안 된다", 0, fallbacks)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, fallbacks)
    }

    @Test
    fun `재생이 시작되면 폴백하지 않는다`() = runTest {
        var fallbacks = 0
        val watchdog = VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        watchdog.start()
        advanceTimeBy(1_000)
        watchdog.onVideoStarted()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(0, fallbacks)
    }

    @Test
    fun `재생 실패를 보고하면 기다리지 않고 즉시 폴백한다`() = runTest {
        var fallbacks = 0
        val watchdog = VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        watchdog.start()
        advanceTimeBy(100)
        watchdog.onVideoFailed()
        runCurrent()
        assertEquals(1, fallbacks)

        // 타임아웃이 지나도 두 번 폴백하지 않는다.
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(1, fallbacks)
    }

    @Test
    fun `재생 시작 뒤 실패를 보고하면 폴백한다`() = runTest {
        var fallbacks = 0
        val watchdog = VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        watchdog.start()
        watchdog.onVideoStarted()
        advanceTimeBy(10_000)
        watchdog.onVideoFailed()
        runCurrent()

        assertEquals("재생 중 오류도 알람이 멎지 않게 폴백해야 한다", 1, fallbacks)
    }

    @Test
    fun `시작하지 않았으면 타임아웃이 지나도 아무 일도 없다`() = runTest {
        var fallbacks = 0
        VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(0, fallbacks)
    }

    @Test
    fun `폴백은 한 번만 일어난다`() = runTest {
        var fallbacks = 0
        val watchdog = VideoPlaybackWatchdog(this, timeoutMs = 5_000) { fallbacks++ }

        watchdog.start()
        advanceTimeBy(6_000)
        runCurrent()
        watchdog.onVideoFailed()
        watchdog.onVideoFailed()
        runCurrent()

        assertEquals(1, fallbacks)
    }
}
