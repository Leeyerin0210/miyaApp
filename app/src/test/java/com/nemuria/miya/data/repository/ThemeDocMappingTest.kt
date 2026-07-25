package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeKind
import com.nemuria.miya.domain.model.ThemeUnlockMethod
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
        assertEquals(ThemeKind.SKIN, themeKindOf("무엇인가"))
        assertEquals(ThemeKind.VOICE_PACK, themeKindOf("voicePack"))
    }

    @Test
    fun `unlockMethod 필드가 없으면 무료로 본다`() {
        assertEquals(ThemeUnlockMethod.FREE, unlockMethodOf(null))
        assertEquals(ThemeUnlockMethod.FREE, unlockMethodOf("free"))
        assertEquals(ThemeUnlockMethod.CODE, unlockMethodOf("code"))
    }

    @Test
    fun `보이스팩은 적용할 수 없고 스킨 테마는 적용할 수 있다`() {
        assertTrue(theme("skin").isApplicable)
        assertFalse(theme("pack", kind = ThemeKind.VOICE_PACK).isApplicable)
    }

    @Test
    fun `whereIn 한도를 넘으면 나눠서 질의한다`() {
        val ids = (1..70).map { "t$it" }
        val chunks = chunkForWhereIn(ids)
        assertEquals(listOf(30, 30, 10), chunks.map { it.size })
        assertEquals(ids, chunks.flatten())
    }

    @Test
    fun `테마가 적으면 한 번에 질의한다`() {
        assertEquals(1, chunkForWhereIn(listOf("a", "b")).size)
        assertTrue(chunkForWhereIn(emptyList()).isEmpty())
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

    @Test
    fun `테마가 하나도 없으면 고를 수 없다`() {
        assertEquals(null, defaultThemeIdFrom(emptyList()))
    }

    @Test
    fun `무료 목록과 개방된 숨김 테마를 합친다`() {
        val merged = mergeThemes(
            free = listOf(theme("free1"), theme("free2")),
            unlockedDocs = listOf(theme("hidden1")),
            unlockedIds = setOf("hidden1"),
        )
        assertEquals(listOf("free1", "free2", "hidden1"), merged.map { it.id })
    }

    @Test
    fun `개방 여부는 unlocks 집합으로 정한다`() {
        val merged = mergeThemes(
            free = listOf(theme("받은것"), theme("안받은것")),
            unlockedDocs = emptyList(),
            unlockedIds = setOf("받은것"),
        )
        assertTrue(merged.first { it.id == "받은것" }.isUnlocked)
        assertFalse(merged.first { it.id == "안받은것" }.isUnlocked)
    }

    @Test
    fun `기본 테마는 unlocks에 없어도 개방된 것으로 본다`() {
        val merged = mergeThemes(
            free = listOf(theme("nemuria_miya", isDefault = true)),
            unlockedDocs = emptyList(),
            unlockedIds = emptySet(),
        )
        assertTrue(merged.single().isUnlocked)
    }

    @Test
    fun `양쪽에 같은 테마가 있으면 무료 목록 쪽 순서를 지킨다`() {
        val merged = mergeThemes(
            free = listOf(theme("a"), theme("b")),
            unlockedDocs = listOf(theme("b"), theme("c")),
            unlockedIds = setOf("b", "c"),
        )
        assertEquals(listOf("a", "b", "c"), merged.map { it.id })
    }
}
