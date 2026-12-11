package com.nemuria.miya.ui.shop

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoicePack
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryFilteringTest {

    private val skinA = Theme(id = "skin_a", name = "할로윈 미야")
    private val skinB = Theme(id = "skin_b", name = "새벽")
    private val packA = VoicePack(id = "pack_a", name = "생일 대사 모음")
    private val packB = VoicePack(id = "pack_b", name = "할로윈 보이스")
    private val themes = listOf(skinA, skinB)
    private val packs = listOf(packA, packB)

    @Test
    fun `검색어가 이름에 들어간 것만 남긴다`() {
        assertEquals(listOf(skinA), filterByName(themes, "할로윈") { it.name })
        assertEquals(listOf(packB), filterByName(packs, "할로윈") { it.name })
    }

    @Test
    fun `검색어는 대소문자를 가리지 않고 앞뒤 공백을 무시한다`() {
        val english = Theme(id = "e", name = "Halloween Miya")
        assertEquals(listOf(english), filterByName(listOf(english), "  halloween ") { it.name })
    }

    @Test
    fun `공백만 있는 검색어는 아무것도 걸러내지 않는다`() {
        assertEquals(themes, filterByName(themes, "   ") { it.name })
        assertEquals(packs, filterByName(packs, "") { it.name })
    }

    @Test
    fun `걸리는 것이 없으면 빈 목록이다`() {
        assertEquals(emptyList<Theme>(), filterByName(themes, "없는이름") { it.name })
    }

    private val def = Theme(id = "def", name = "기본", isDefault = true)
    private val winter = Theme(id = "winter", name = "겨울밤")
    private val all = listOf(def, winter)

    @Test fun `테마에 연결된 팩만 고른다`() {
        val p = VoicePack("p", "겨울 인사", themeIds = listOf("winter"))
        assertEquals(listOf(p), packsForTheme(winter, all, listOf(p)))
        assertEquals(emptyList<VoicePack>(), packsForTheme(def, all, listOf(p)))
    }

    @Test fun `팩 하나가 여러 테마에 나온다`() {
        val p = VoicePack("p", "공용", themeIds = listOf("def", "winter"))
        assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
        assertEquals(listOf(p), packsForTheme(winter, all, listOf(p)))
    }

    @Test fun `연결 없는 팩은 기본 테마에 붙는다`() {
        val p = VoicePack("p", "옛 팩")
        assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
        assertEquals(emptyList<VoicePack>(), packsForTheme(winter, all, listOf(p)))
    }

    @Test fun `보이지 않는 테마만 가리키는 팩도 기본 테마에 붙는다`() {
        val p = VoicePack("p", "지워진 테마 팩", themeIds = listOf("gone"))
        assertEquals(listOf(p), packsForTheme(def, all, listOf(p)))
    }

    @Test fun `기본 테마가 없으면 첫 테마에 붙는다`() {
        val p = VoicePack("p", "옛 팩")
        val noDefault = listOf(winter, Theme(id = "b", name = "봄"))
        assertEquals(listOf(p), packsForTheme(winter, noDefault, listOf(p)))
    }
}
