package com.nemuria.miya.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class MemberUiOfTest {
    @Test fun `서버가 숫자로 쓴 tier를 읽는다`() {
        val m = memberUiOf(mapOf("subscribed" to true, "subMonth" to 5L, "tier" to 1L, "followDate" to "2024-01-02"))
        assertEquals(MemberUi(subscribed = true, subMonth = 5, tier = 1, followDate = "2024-01-02"), m)
    }

    @Test fun `Double로 온 숫자도 읽는다`() {
        val m = memberUiOf(mapOf("subscribed" to true, "subMonth" to 3.0, "tier" to 2.0))
        assertEquals(3, m.subMonth)
        assertEquals(2, m.tier)
    }

    @Test fun `타입이 틀리면 던지지 않고 기본값을 쓴다`() {
        val m = memberUiOf(mapOf("subscribed" to "yes", "subMonth" to "5", "tier" to "TIER_1", "followDate" to 20240102L))
        assertEquals(MemberUi(subscribed = false, subMonth = 0, tier = null, followDate = null), m)
    }

    @Test fun `빈 문서는 기본값이다`() {
        assertEquals(MemberUi(subscribed = false, subMonth = 0, tier = null, followDate = null), memberUiOf(emptyMap()))
    }
}
