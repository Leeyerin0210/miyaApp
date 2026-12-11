package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePrimaryHexTest {

    @Test fun `다크 모드면 다크 색을 고른다`() {
        val t = Theme(id = "t", name = "n", primaryHex = "#111111", primaryDarkHex = "#EEEEEE")
        assertEquals("#EEEEEE", t.primaryHexFor(isDark = true))
        assertEquals("#111111", t.primaryHexFor(isDark = false))
    }

    @Test fun `다크 색이 없으면 밝은 색과 같다`() {
        val t = Theme(id = "t", name = "n", primaryHex = "#111111")
        assertEquals("#111111", t.primaryHexFor(isDark = true))
    }
}
