package com.nemuria.miya.util

import com.nemuria.miya.domain.model.Entitlement
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedVoiceGuardTest {

    private val anonymous = Entitlement(signedIn = false, subMonth = null, channelId = null)
    private val notSubscribed = Entitlement(signedIn = true, subMonth = 0, channelId = "c")
    private val threeMonths = Entitlement(signedIn = true, subMonth = 3, channelId = "c")
    private val unresolved = Entitlement(signedIn = true, subMonth = null, channelId = "c", resolved = false)

    @Test fun `팩 정보를 모르면 재생한다`() {
        assertTrue(playableDecision(null, anonymous))
        assertTrue(playableDecision(null, notSubscribed))
    }

    @Test fun `잠긴 팩이고 구독이 모자라면 재생하지 않는다`() {
        assertFalse(playableDecision(6, threeMonths))
        assertFalse(playableDecision(1, notSubscribed))
        assertFalse(playableDecision(1, anonymous))
    }

    @Test fun `공개 팩은 익명도 재생한다`() = assertTrue(playableDecision(0, anonymous))

    @Test fun `구독 개월수가 충분하면 재생한다`() = assertTrue(playableDecision(3, threeMonths))

    @Test fun `구독 상태를 아직 모르면 재생한다`() = assertTrue(playableDecision(6, unresolved))

    @Test fun `팩을 찾다가 오류가 나면 재생한다`() = runTest {
        assertTrue(playableWithin(1_000, notSubscribed) { error("캐시에 없음") })
    }

    @Test fun `팩을 찾는 데 시간이 걸리면 기다리지 않고 재생한다`() = runTest {
        assertTrue(playableWithin(1_000, notSubscribed) { awaitCancellation() })
    }

    @Test fun `찾은 팩이 잠겨 있으면 재생하지 않는다`() = runTest {
        assertFalse(playableWithin(1_000, notSubscribed) { 3 })
    }

    @Test fun `구독 상태를 모르면 팩을 찾지도 않고 재생한다`() = runTest {
        var looked = false
        assertTrue(playableWithin(1_000, unresolved) { looked = true; 3 })
        assertFalse(looked)
    }
}
