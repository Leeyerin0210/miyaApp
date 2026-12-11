package com.nemuria.miya.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {

    @Test
    fun `보통 폰 세로는 한 칸이다`() {
        assertFalse(isTwoPaneWindow(widthDp = 411, heightDp = 891))
    }

    @Test
    fun `접은 폴더블 커버 화면은 한 칸이다`() {
        assertFalse(isTwoPaneWindow(widthDp = 384, heightDp = 845))
    }

    @Test
    fun `펼친 폴더블은 두 칸이다`() {
        assertTrue(isTwoPaneWindow(widthDp = 851, heightDp = 834)) // 픽셀 9 프로 폴드
        assertTrue(isTwoPaneWindow(widthDp = 673, heightDp = 841)) // 갤럭시 Z 폴드
    }

    @Test
    fun `폰을 가로로 눕히면 폭이 넓어도 한 칸이다`() {
        assertFalse(isTwoPaneWindow(widthDp = 891, heightDp = 411))
    }

    @Test
    fun `태블릿은 가로세로 모두 두 칸이다`() {
        assertTrue(isTwoPaneWindow(widthDp = 1280, heightDp = 800))
        assertTrue(isTwoPaneWindow(widthDp = 800, heightDp = 1280))
    }
}
