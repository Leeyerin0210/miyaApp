package com.nemuria.miya.ui.permission

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmPermissionStateTest {

    private val allGranted = AlarmPermissionState(
        notification = true,
        exactAlarm = true,
        fullScreenIntent = true,
    )

    @Test
    fun `셋이 모두 허용돼야 allGranted다`() {
        assertTrue(allGranted.allGranted)
    }

    @Test
    fun `하나라도 빠지면 allGranted가 아니다`() {
        assertFalse(allGranted.copy(notification = false).allGranted)
        assertFalse(allGranted.copy(exactAlarm = false).allGranted)
        assertFalse(allGranted.copy(fullScreenIntent = false).allGranted)
    }

    @Test
    fun `권한이 모자라면 게이트를 보여준다`() {
        assertTrue(shouldShowPermissionGate(allGranted.copy(exactAlarm = false), currentScreen = "home"))
    }

    @Test
    fun `권한이 다 있으면 게이트를 보여주지 않는다`() {
        assertFalse(shouldShowPermissionGate(allGranted, currentScreen = "home"))
    }

    @Test
    fun `로그인 화면에서는 권한이 모자라도 게이트를 보여주지 않는다`() {
        val missing = allGranted.copy(notification = false)
        assertFalse(shouldShowPermissionGate(missing, currentScreen = "login"))
        assertFalse(shouldShowPermissionGate(missing, currentScreen = "email_auth"))
    }

    @Test
    fun `로그인 외 화면에서는 모두 게이트 대상이다`() {
        val missing = allGranted.copy(fullScreenIntent = false)
        listOf("home", "alarm", "schedule", "gallery", "profile").forEach { screen ->
            assertTrue("$screen 에서 게이트가 떠야 한다", shouldShowPermissionGate(missing, screen))
        }
    }
}
