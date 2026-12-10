package com.nemuria.miya.ui.theme

import com.nemuria.miya.domain.model.Entitlement
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRevertTest {

    private val anonymous = Entitlement(signedIn = false, subMonth = null, channelId = null)
    private fun member(subMonth: Int) = Entitlement(signedIn = true, subMonth = subMonth, channelId = "c")

    @Test fun `공개 테마는 되돌리지 않는다`() = assertFalse(shouldRevertTheme(0, anonymous))

    @Test fun `개월수를 채웠으면 되돌리지 않는다`() = assertFalse(shouldRevertTheme(3, member(5)))

    @Test fun `구독이 끝나 잠기면 되돌린다`() = assertTrue(shouldRevertTheme(3, member(0)))

    @Test fun `로그아웃해 잠기면 되돌린다`() = assertTrue(shouldRevertTheme(1, anonymous))

    @Test fun `구독 상태를 모를 때는 되돌리지 않는다`() =
        assertFalse(shouldRevertTheme(3, Entitlement(true, null, "c", resolved = false)))
}
