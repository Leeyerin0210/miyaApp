package com.nemuria.miya.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHostLayoutTest {

    @Test
    fun `한 칸에서는 목록 위에 무엇이든 있으면 설정 안에서 뒤로간다`() {
        assertFalse(settingsBackEnabled(stackSize = 1, twoPane = false))
        assertTrue(settingsBackEnabled(stackSize = 2, twoPane = false))
        assertTrue(settingsBackEnabled(stackSize = 3, twoPane = false))
    }

    @Test
    fun `두 칸에서는 묶음 안의 하위 화면이 열렸을 때만 설정 안에서 뒤로간다`() {
        assertFalse(settingsBackEnabled(stackSize = 1, twoPane = true))
        assertFalse(settingsBackEnabled(stackSize = 2, twoPane = true))
        assertTrue(settingsBackEnabled(stackSize = 3, twoPane = true))
    }

    @Test
    fun `아무것도 고르지 않았으면 오른쪽에 맨 위 묶음을 연다`() {
        assertEquals(SettingsRoute.Account, settingsPaneRoute(listOf(SettingsRoute.Main)))
    }

    @Test
    fun `하위 화면이 열려 있어도 오른쪽 묶음은 그 부모다`() {
        assertEquals(
            SettingsRoute.Broadcast,
            settingsPaneRoute(listOf(SettingsRoute.Main, SettingsRoute.Broadcast, SettingsRoute.Dnd)),
        )
    }
}
