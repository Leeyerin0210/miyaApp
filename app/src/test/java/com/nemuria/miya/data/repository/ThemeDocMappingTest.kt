package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.BundledFont
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeFont
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeDocMappingTest {

    private fun theme(id: String, isDefault: Boolean = false, minSubMonth: Int = 0) =
        Theme(id = id, name = id, isDefault = isDefault, minSubMonth = minSubMonth)

    @Test
    fun `font 필드가 없으면 기본 글꼴이다`() {
        assertEquals(ThemeFont.Default, themeFontOf(null, null, null))
        assertEquals(ThemeFont.Default, themeFontOf("알수없는값", null, null))
    }

    @Test
    fun `앱에 든 글꼴은 키로 고른다`() {
        assertEquals(ThemeFont.Bundled(BundledFont.PRETENDARD), themeFontOf("pretendard", null, null))
        assertEquals(ThemeFont.Bundled(BundledFont.HEIR), themeFontOf("heir", "https://무시됨", null))
    }

    @Test
    fun `서버 글꼴은 custom과 fontUrl이 함께 있어야 한다`() {
        assertEquals(
            ThemeFont.Remote(regularUrl = "https://a", boldUrl = "https://b"),
            themeFontOf(CUSTOM_FONT_KEY, "https://a", "https://b"),
        )
        assertEquals(ThemeFont.Remote(regularUrl = "https://a", boldUrl = null), themeFontOf(CUSTOM_FONT_KEY, "https://a", ""))
    }

    @Test
    fun `custom인데 파일이 아직 없으면 기본 글꼴이다`() {
        assertEquals(ThemeFont.Default, themeFontOf(CUSTOM_FONT_KEY, null, null))
        assertEquals(ThemeFont.Default, themeFontOf(CUSTOM_FONT_KEY, "  ", "https://b"))
    }

    @Test
    fun `목소리·영상의 팩은 packId를 먼저 보고 없으면 옛 themeId를 쓴다`() {
        assertEquals("pack", assetPackIdOf("pack", "theme"))
        assertEquals("theme", assetPackIdOf(null, "theme"))
        assertEquals("theme", assetPackIdOf("", "theme"))
        assertEquals("", assetPackIdOf(null, null))
    }

    @Test
    fun `isDefault로 표시된 테마를 기본으로 고른다`() {
        val themes = listOf(theme("first"), theme("HYxE5HrM24Ug0XnXFu4A", isDefault = true))
        assertEquals("HYxE5HrM24Ug0XnXFu4A", defaultThemeIdFrom(themes))
    }

    @Test
    fun `표시가 없으면 첫 테마라도 쓴다`() {
        assertEquals("first", defaultThemeIdFrom(listOf(theme("first"), theme("second"))))
    }

    /**
     * 표시가 없을 때 "첫 테마"는 넘겨받은 순서에 달려 있다. 호출부가 order 순으로
     * 정렬해 넘겨야 하는 이유이고, 그 책임이 어느 쪽에 있는지를 못박아 둔다.
     */
    @Test
    fun `표시가 없으면 넘겨받은 순서가 결과를 정한다`() {
        assertEquals("second", defaultThemeIdFrom(listOf(theme("second"), theme("first"))))
    }

    @Test
    fun `테마가 하나도 없으면 고를 수 없다`() {
        assertEquals(null, defaultThemeIdFrom(emptyList()))
    }

    /** 기본 테마가 잠겨 있으면 비구독자의 홈이 열리지 않는다. 잠긴 테마는 기본이 될 수 없다. */
    @Test
    fun `잠긴 테마는 isDefault여도 기본으로 고르지 않는다`() {
        val themes = listOf(theme("locked", isDefault = true, minSubMonth = 3), theme("open"))
        assertEquals("open", defaultThemeIdFrom(themes))
    }

    @Test
    fun `잠기지 않은 테마 중 isDefault를 먼저 고른다`() {
        val themes = listOf(theme("lockedFirst", minSubMonth = 1), theme("open"), theme("openDefault", isDefault = true))
        assertEquals("openDefault", defaultThemeIdFrom(themes))
    }

    @Test
    fun `표시가 없으면 잠기지 않은 첫 테마를 쓴다`() {
        val themes = listOf(theme("lockedFirst", minSubMonth = 1), theme("open"))
        assertEquals("open", defaultThemeIdFrom(themes))
    }

    @Test
    fun `모든 테마가 잠겼으면 고를 수 없다`() {
        assertEquals(null, defaultThemeIdFrom(listOf(theme("a", isDefault = true, minSubMonth = 1))))
    }
}
