package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LockStateTest {

    private val anonymous = Entitlement(signedIn = false, subMonth = null, channelId = null)
    private fun member(subMonth: Int) = Entitlement(signedIn = true, subMonth = subMonth, channelId = "c")

    @Test fun `공개 테마는 익명에게도 열린다`() =
        assertEquals(LockState.Open, SubscriberLock.lockState(0, anonymous))

    @Test fun `개월수를 채운 구독자에게 열린다`() =
        assertEquals(LockState.Open, SubscriberLock.lockState(3, member(3)))

    @Test fun `구독 상태를 아직 모르면 연다`() =
        assertEquals(
            LockState.Open,
            SubscriberLock.lockState(3, Entitlement(true, null, "c", resolved = false)),
        )

    @Test fun `로그인하지 않았으면 로그인이 필요하다`() =
        assertEquals(LockState.NeedLogin, SubscriberLock.lockState(3, anonymous))

    @Test fun `로그인했지만 구독하지 않았으면 구독이 필요하다`() =
        assertEquals(LockState.NeedSubscription, SubscriberLock.lockState(1, member(0)))

    @Test fun `개월수가 모자라면 필요한 개월수와 지금 개월수를 알린다`() =
        assertEquals(LockState.NeedMonths(required = 3, current = 1), SubscriberLock.lockState(3, member(1)))
}

class PackPickTest {

    private val packs = listOf(VoicePack("open", "공개"), VoicePack("sub3", "3개월", minSubMonth = 3))

    @Test fun `개월수가 모자란 팩만 잠긴다`() =
        assertEquals(
            mapOf("sub3" to 3),
            SubscriberLock.lockedPacks(packs, Entitlement(true, 1, "c")),
        )

    @Test fun `열린 팩은 고를 수 있다`() =
        assertEquals(true, SubscriberLock.canPick("open", isOriginal = false, lockedPacks = mapOf("sub3" to 3)))

    @Test fun `잠긴 팩은 새로 고르지 못한다`() =
        assertEquals(false, SubscriberLock.canPick("sub3", isOriginal = false, lockedPacks = mapOf("sub3" to 3)))

    @Test fun `잠긴 팩이라도 원래 쓰던 것은 고를 수 있다`() =
        assertEquals(true, SubscriberLock.canPick("sub3", isOriginal = true, lockedPacks = mapOf("sub3" to 3)))

    @Test fun `잠금을 아직 모르면 새로 고르지 못한다`() =
        assertEquals(false, SubscriberLock.canPick("open", isOriginal = false, lockedPacks = null))

    @Test fun `잠금을 아직 몰라도 원래 쓰던 것은 고를 수 있다`() =
        assertEquals(true, SubscriberLock.canPick("open", isOriginal = true, lockedPacks = null))
}
