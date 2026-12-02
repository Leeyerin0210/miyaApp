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
        assertTrue(shouldShowPermissionGate(allGranted.copy(exactAlarm = false)))
    }

    @Test
    fun `권한이 다 있으면 게이트를 보여주지 않는다`() {
        assertFalse(shouldShowPermissionGate(allGranted))
    }

    @Test
    fun `권한 하나만 모자라도 게이트를 보여준다`() {
        assertTrue(shouldShowPermissionGate(allGranted.copy(notification = false)))
        assertTrue(shouldShowPermissionGate(allGranted.copy(exactAlarm = false)))
        assertTrue(shouldShowPermissionGate(allGranted.copy(fullScreenIntent = false)))
    }

}
