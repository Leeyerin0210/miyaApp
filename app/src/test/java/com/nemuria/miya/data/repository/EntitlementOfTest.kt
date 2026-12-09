package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Entitlement
import org.junit.Assert.assertEquals
import org.junit.Test

class EntitlementOfTest {

    @Test fun `익명 세션은 로그인도 구독도 아니다`() {
        assertEquals(Entitlement(false, null, null), entitlementOf("anon123", emptyMap()))
    }

    @Test fun `세션이 없으면 로그인이 아니다`() {
        assertEquals(Entitlement(false, null, null), entitlementOf(null, emptyMap()))
    }

    @Test fun `치지직 유저의 Long 클레임을 읽는다`() {
        assertEquals(Entitlement(true, 3, "abc"), entitlementOf("chzzk_abc", mapOf("subMonth" to 3L)))
    }

    @Test fun `치지직 유저의 Double 클레임을 읽는다`() {
        assertEquals(Entitlement(true, 3, "abc"), entitlementOf("chzzk_abc", mapOf("subMonth" to 3.0)))
    }

    @Test fun `클레임이 아직 없는 치지직 유저는 구독 0개월이다`() {
        assertEquals(Entitlement(true, 0, "abc"), entitlementOf("chzzk_abc", emptyMap()))
    }

    @Test fun `익명 세션의 클레임은 무시한다`() {
        assertEquals(Entitlement(false, null, null), entitlementOf("anon123", mapOf("subMonth" to 5L)))
    }
}
