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
