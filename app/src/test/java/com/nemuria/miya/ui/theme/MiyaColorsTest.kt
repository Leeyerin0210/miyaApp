package com.nemuria.miya.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MiyaColorsTest {

    private fun Color.channels(): Triple<Int, Int, Int> {
        val argb = toArgb()
        return Triple((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
    }

    /** 부동소수 왕복 때문에 채널당 ±2까지 허용한다. */
    private fun assertColorNear(expectedHex: String, actual: Color) {
        val (er, eg, eb) = expectedHex.toColor().channels()
        val (ar, ag, ab) = actual.channels()
        val ok = abs(er - ar) <= 2 && abs(eg - ag) <= 2 && abs(eb - ab) <= 2
        assertTrue("기대 $expectedHex, 실제 ($ar,$ag,$ab)", ok)
    }

    @Test
    fun `고정 중성 상수는 기존 기본 팔레트를 그대로 승계한다`() {
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertEquals("#F5F5F5".toColor().toArgb(), light.background.toArgb())
        assertEquals("#FFFFFF".toColor().toArgb(), light.surface.toArgb())
        assertEquals("#EDEBE8".toColor().toArgb(), light.surfaceMuted.toArgb())
        assertEquals("#3A3632".toColor().toArgb(), light.ink.toArgb())
        assertEquals("#9C9892".toColor().toArgb(), light.inkMuted.toArgb())

        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertEquals("#1A1A1A".toColor().toArgb(), dark.background.toArgb())
        assertEquals("#242424".toColor().toArgb(), dark.surface.toArgb())
        assertEquals("#2E2C29".toColor().toArgb(), dark.surfaceMuted.toArgb())
        assertEquals("#EDEBE8".toColor().toArgb(), dark.ink.toArgb())
        assertEquals("#8A8680".toColor().toArgb(), dark.inkMuted.toArgb())
    }

    @Test
    fun `primary는 넘긴 값을 그대로 쓴다`() {
        val c = buildMiyaColors("#800101".toColor(), isDark = false)
        assertEquals("#800101".toColor().toArgb(), c.primary.toArgb())
    }

    @Test
    fun `secondary는 기본 primary에서 기존 값과 같은 계열로 파생된다`() {
        // blend(#C5A059, #F5F5F5, 0.22) — 손으로 고르던 #D9BE84와 같은 계열
        assertColorNear("#D0B37B", buildMiyaColors(DefaultPrimaryLightHex.toColor(), false).secondary)
        // blend(#D9B978, #1A1A1A, 0.22) — 손으로 고르던 #C9A66B와 같은 계열
        assertColorNear("#AF9663", buildMiyaColors(DefaultPrimaryDarkHex.toColor(), true).secondary)
    }

    @Test
    fun `secondary는 라이트에서 밝아지고 다크에서 어두워진다`() {
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertTrue("라이트에선 바탕 쪽으로 밝아져야 한다", light.secondary.red > light.primary.red)

        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertTrue("다크에선 바탕 쪽으로 가라앉아야 한다", dark.secondary.red < dark.primary.red)
    }

    @Test
    fun `onPrimary는 기존 동작을 재현한다`() {
        // 라이트 primary #C5A059 는 휘도 0.38 -> 흰 글자
        val light = buildMiyaColors(DefaultPrimaryLightHex.toColor(), isDark = false)
        assertEquals(Color.White.toArgb(), light.onPrimary.toArgb())

        // 다크 primary #D9B978 은 휘도 0.51 -> 어두운 글자
        val dark = buildMiyaColors(DefaultPrimaryDarkHex.toColor(), isDark = true)
        assertEquals(dark.ink.toArgb(), dark.onPrimary.toArgb())
    }

    @Test
    fun `어두운 primary를 골라도 그 위 글자는 흰색이 된다`() {
        val c = buildMiyaColors("#800101".toColor(), isDark = false)
        assertEquals(Color.White.toArgb(), c.onPrimary.toArgb())
    }

    @Test
    fun `기본 상수는 기본 primary로 만든 것과 같다`() {
        assertEquals(
            buildMiyaColors(DefaultPrimaryLightHex.toColor(), false).primary.toArgb(),
            MiyaDefaultColors.primary.toArgb(),
        )
        assertEquals(
            buildMiyaColors(DefaultPrimaryDarkHex.toColor(), true).primary.toArgb(),
            MiyaDefaultDarkColors.primary.toArgb(),
        )
    }
}
