package com.nemuria.miya.ui.legal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartConsentTest {
    @Test fun `처음에는 아무것도 체크되지 않아 시작할 수 없다`() =
        assertFalse(StartConsent().canStart)

    @Test fun `약관 동의와 만 14세 확인을 모두 해야 시작할 수 있다`() {
        assertFalse(StartConsent(terms = true).canStart)
        assertFalse(StartConsent(age = true).canStart)
        assertTrue(StartConsent(terms = true, age = true).canStart)
    }

    @Test fun `저장된 판이 지금 판과 같아야 다시 묻지 않는다`() {
        assertFalse(startConsentGiven(null))
        assertFalse(startConsentGiven("2026-01-01"))
        assertTrue(startConsentGiven(START_CONSENT_VERSION))
    }
}
