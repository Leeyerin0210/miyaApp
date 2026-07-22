package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorParsingTest {

    @Test
    fun `6자리 hex를 불투명 색으로 파싱한다`() {
        assertEquals(0xFFC5A059.toInt(), "#C5A059".toColor().toArgb())
    }

    @Test
    fun `앞의 샵 없이도 파싱한다`() {
        assertEquals(0xFFC5A059.toInt(), "C5A059".toColor().toArgb())
    }

    @Test
    fun `8자리 hex는 알파를 포함해 파싱한다`() {
        assertEquals(0xAAFFD700.toInt(), "#AAFFD700".toColor().toArgb())
    }

    @Test
    fun `잘못된 문자열은 회색으로 폴백한다`() {
        assertEquals(Color.Gray.toArgb(), "#GGGGGG".toColor().toArgb())
        assertEquals(Color.Gray.toArgb(), "허접".toColor().toArgb())
        assertEquals(Color.Gray.toArgb(), "".toColor().toArgb())
    }

    @Test
    fun `앞뒤 공백을 무시한다`() {
        assertEquals(0xFFC5A059.toInt(), "  #C5A059  ".toColor().toArgb())
    }
}
