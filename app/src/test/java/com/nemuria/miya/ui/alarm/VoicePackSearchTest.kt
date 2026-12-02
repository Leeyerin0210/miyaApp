package com.nemuria.miya.ui.alarm

import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.model.VoicePack
import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePackSearchTest {

    private val morning = VoicePack("morning", "아침 기상")
    private val night = VoicePack("night", "잘자요")
    private val map = mapOf(
        morning to listOf(VoiceAsset("v1", "morning", "일어나 아침이야", "u"), VoiceAsset("v2", "morning", "오늘도 화이팅", "u")),
        night to listOf(VoiceAsset("v3", "night", "잘자 Miya", "u")),
    )

    @Test
    fun `목소리 이름에 검색어가 든 팩만 고른다`() {
        assertEquals(setOf("morning"), packIdsMatching(map, "화이팅"))
    }

    @Test
    fun `팩 이름이 아니라 목소리 이름으로 찾는다`() {
        assertEquals(emptySet<String>(), packIdsMatching(map, "기상"))
    }

    @Test
    fun `대소문자와 앞뒤 공백은 무시한다`() {
        assertEquals(setOf("night"), packIdsMatching(map, "  miya "))
    }

    @Test
    fun `검색어가 비면 아무 팩도 고르지 않는다`() {
        assertEquals(emptySet<String>(), packIdsMatching(map, "   "))
    }
}
