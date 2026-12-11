package com.nemuria.miya.ui.shop

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeGridColumnsTest {

    @Test
    fun `폰과 접은 폴더블은 지금처럼 3열이다`() {
        assertEquals(3, themeGridColumns(360))
        assertEquals(3, themeGridColumns(411))
        assertEquals(3, themeGridColumns(384)) // 픽셀 폴드 커버 화면
    }

    @Test
    fun `펼친 폴더블은 4열이나 5열이다`() {
        assertEquals(4, themeGridColumns(673)) // 갤럭시 Z 폴드
        assertEquals(5, themeGridColumns(851)) // 픽셀 9 프로 폴드
    }

    @Test
    fun `아주 넓은 창도 6열을 넘지 않는다`() {
        assertEquals(6, themeGridColumns(1280))
    }
}
