package com.nemuria.miya.ui.settings

import com.nemuria.miya.data.repository.MemberUi
import com.nemuria.miya.domain.model.Entitlement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountStatusTest {

    private fun member(subscribed: Boolean, subMonth: Int) =
        MemberUi(subscribed = subscribed, subMonth = subMonth, tier = null, followDate = null)

    private fun claim(subMonth: Int?) = Entitlement(true, subMonth, "abc")

    @Test fun `구독 중이면 개월수를 보여 준다`() {
        assertEquals("구독 5개월째", subscriptionStatusText(member(true, 5), claim(5)))
    }

    @Test fun `구독하지 않았으면 구독 중이 아니에요`() {
        assertEquals("구독 중이 아니에요", subscriptionStatusText(member(false, 3), claim(0)))
        assertEquals("구독 중이 아니에요", subscriptionStatusText(member(true, 0), claim(0)))
    }

    @Test fun `회원 문서를 아직 못 읽었으면 클레임을 쓴다`() {
        assertEquals("구독 2개월째", subscriptionStatusText(null, claim(2)))
        assertEquals("구독 중이 아니에요", subscriptionStatusText(null, claim(null)))
    }

    @Test fun `권한으로 더 열려 있으면 그 개월수를 알려 준다`() {
        assertEquals("구독자 테마는 6개월 기준으로 열려요", grantText(member(true, 2), claim(6)))
        assertEquals("구독자 테마는 3개월 기준으로 열려요", grantText(member(false, 5), claim(3)))
    }

    @Test fun `권한이 없거나 모르면 안내하지 않는다`() {
        assertNull(grantText(member(true, 5), claim(5)))
        assertNull(grantText(null, claim(6)))
        assertNull(grantText(member(true, 5), claim(null)))
    }
}
