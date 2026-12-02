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
    fun `칩은 테마와 보이스팩 둘뿐이다`() {
        assertEquals(listOf(GalleryFilter.SKIN, GalleryFilter.VOICE_PACK), GalleryFilter.entries)
    }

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
}
