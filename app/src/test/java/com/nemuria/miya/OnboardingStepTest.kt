package com.nemuria.miya

import com.nemuria.miya.ui.onboarding.OnboardingStep
import com.nemuria.miya.ui.onboarding.next
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {

    @Test
    fun `HomeIntro 다음 단계는 HomeBroadcast`() {
        assertEquals(OnboardingStep.HomeBroadcast, OnboardingStep.HomeIntro.next())
    }

    @Test
    fun `HomeBroadcast 다음 단계는 AlarmVoice`() {
        assertEquals(OnboardingStep.AlarmVoice, OnboardingStep.HomeBroadcast.next())
    }

    @Test
    fun `AlarmVoice가 마지막 단계라 다음이 없다`() {
        assertNull(OnboardingStep.AlarmVoice.next())
    }
}
