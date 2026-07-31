package com.nemuria.miya.ui.shop

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryFilteringTest {

    private val skinA = Theme(id = "skin_a", name = "할로윈 미야")
    private val skinB = Theme(id = "skin_b", name = "새벽")
    private val packA = Theme(id = "pack_a", name = "생일 대사 모음", kind = ThemeKind.VOICE_PACK)
    private val packB = Theme(id = "pack_b", name = "할로윈 보이스", kind = ThemeKind.VOICE_PACK)
    private val all = listOf(skinA, skinB, packA, packB)

    @Test
    fun `칩은 테마와 보이스팩 둘뿐이다`() {
        assertEquals(listOf(GalleryFilter.SKIN, GalleryFilter.VOICE_PACK), GalleryFilter.entries)
    }

    @Test
    fun `테마 필터는 스킨만 남긴다`() {
        assertEquals(listOf(skinA, skinB), applyGalleryFilter(all, "", GalleryFilter.SKIN))
    }

    @Test
    fun `보이스팩 필터는 보이스팩만 남긴다`() {
        assertEquals(listOf(packA, packB), applyGalleryFilter(all, "", GalleryFilter.VOICE_PACK))
    }

    @Test
    fun `검색어와 종류 필터는 함께 걸린다`() {
        assertEquals(listOf(packB), applyGalleryFilter(all, "할로윈", GalleryFilter.VOICE_PACK))
        assertEquals(listOf(skinA), applyGalleryFilter(all, "할로윈", GalleryFilter.SKIN))
    }

    @Test
    fun `검색어는 대소문자를 가리지 않고 앞뒤 공백을 무시한다`() {
        val english = Theme(id = "e", name = "Halloween Miya")
        assertEquals(listOf(english), applyGalleryFilter(listOf(english), "  halloween ", GalleryFilter.SKIN))
    }

    @Test
    fun `공백만 있는 검색어는 아무것도 걸러내지 않는다`() {
        assertEquals(listOf(skinA, skinB), applyGalleryFilter(all, "   ", GalleryFilter.SKIN))
        assertEquals(listOf(packA, packB), applyGalleryFilter(all, "   ", GalleryFilter.VOICE_PACK))
    }

    @Test
    fun `걸리는 것이 없으면 빈 목록이다`() {
        assertEquals(emptyList<Theme>(), applyGalleryFilter(all, "없는이름", GalleryFilter.SKIN))
    }
}
