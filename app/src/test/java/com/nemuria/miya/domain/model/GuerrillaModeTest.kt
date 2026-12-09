package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GuerrillaModeTest {
    @Test
    fun `저장된 이름은 그대로 복원된다`() {
        assertEquals(GuerrillaMode.FULLSCREEN, GuerrillaMode.fromStored("FULLSCREEN"))
        assertEquals(GuerrillaMode.OFF, GuerrillaMode.fromStored("OFF"))
    }

    @Test
    fun `모르는 값은 알림으로 돌아간다`() {
        assertEquals(GuerrillaMode.NOTIFICATION, GuerrillaMode.fromStored("garbage"))
    }

    @Test
    fun `null은 알림으로 돌아간다`() {
        assertEquals(GuerrillaMode.NOTIFICATION, GuerrillaMode.fromStored(null))
    }
}
