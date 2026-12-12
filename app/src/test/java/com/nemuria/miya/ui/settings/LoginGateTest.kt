package com.nemuria.miya.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginGateTest {
    @Test fun `만 14세 확인 전에는 누를 수 없다`() =
        assertFalse(loginEnabled(available = true, loggingIn = false, ageConfirmed = false))

    @Test fun `확인하면 누를 수 있다`() =
        assertTrue(loginEnabled(available = true, loggingIn = false, ageConfirmed = true))

    @Test fun `준비 중이거나 로그인 중이면 확인해도 누를 수 없다`() {
        assertFalse(loginEnabled(available = false, loggingIn = false, ageConfirmed = true))
        assertFalse(loginEnabled(available = true, loggingIn = true, ageConfirmed = true))
    }

    @Test fun `안내 문구는 준비 중, 로그인 중, 나이 확인 순으로 보인다`() {
        assertEquals("준비 중이에요", loginDescription(available = false, loggingIn = false, ageConfirmed = false))
        assertEquals("로그인하는 중이에요", loginDescription(available = true, loggingIn = true, ageConfirmed = true))
        assertEquals("만 14세 이상만 로그인할 수 있어요", loginDescription(available = true, loggingIn = false, ageConfirmed = false))
        assertNull(loginDescription(available = true, loggingIn = false, ageConfirmed = true))
    }
}
