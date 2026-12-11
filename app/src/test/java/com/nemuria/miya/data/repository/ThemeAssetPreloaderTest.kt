package com.nemuria.miya.data.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAssetPreloaderTest {

    private val ok: suspend (String) -> Boolean = { true }
    private val fail: suspend (String) -> Boolean = { false }

    @Test
    fun `이미지와 글꼴을 다 받으면 적용할 수 있다`() = runTest {
        assertTrue(preloadThemeAssets("img", listOf("r", "b"), ok, ok))
    }

    @Test
    fun `받을 것이 없는 테마는 오프라인에서도 적용할 수 있다`() = runTest {
        assertTrue(preloadThemeAssets(null, emptyList(), fail, fail))
        assertTrue(preloadThemeAssets("", emptyList(), fail, fail))
    }

    @Test
    fun `메인 이미지를 못 받으면 적용하지 않는다`() = runTest {
        assertFalse(preloadThemeAssets("img", emptyList(), fail, ok))
    }

    @Test
    fun `글꼴 하나라도 못 받으면 적용하지 않는다`() = runTest {
        val loaded = mutableListOf<String>()
        val result = preloadThemeAssets(
            imageUrl = "img",
            fontUrls = listOf("regular", "bold"),
            loadImage = ok,
            loadFont = { url -> loaded += url; url == "regular" },
        )
        assertFalse(result)
        assertEquals(listOf("regular", "bold"), loaded)
    }

    @Test
    fun `받다가 예외가 나도 실패로 본다`() = runTest {
        assertFalse(preloadThemeAssets("img", emptyList(), { error("network") }, ok))
    }

    @Test
    fun `너무 오래 걸리면 실패로 본다`() = runTest {
        val slow: suspend (String) -> Boolean = { delay(60_000); true }
        assertFalse(preloadThemeAssets("img", emptyList(), slow, ok, timeoutMillis = 20_000))
    }
}
