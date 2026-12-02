package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeDocMappingTest {

    private fun theme(
        id: String,
        isDefault: Boolean = false,
        kind: ThemeKind = ThemeKind.SKIN,
    ) = Theme(id = id, name = id, isDefault = isDefault, kind = kind)

    @Test
    fun `kind 필드가 없으면 스킨 테마로 본다`() {
        assertEquals(ThemeKind.SKIN, themeKindOf(null))
        assertEquals(ThemeKind.SKIN, themeKindOf("skin"))
        assertEquals(ThemeKind.SKIN, themeKindOf("알수없는값"))
        assertEquals(ThemeKind.VOICE_PACK, themeKindOf("voicePack"))
    }

    @Test
    fun `보이스팩은 적용할 수 없고 스킨 테마는 적용할 수 있다`() {
        assertTrue(theme("skin").isApplicable)
        assertFalse(theme("pack", kind = ThemeKind.VOICE_PACK).isApplicable)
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
}
