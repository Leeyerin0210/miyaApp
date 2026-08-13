package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPlaybackMetaTest {

    @Test
    fun `쓴 값을 그대로 읽는다`() {
        val playback = VideoPlayback(0.42f, 0.31f)

        assertEquals(playback, parsePlaybackMeta(formatPlaybackMeta(playback)))
    }

    @Test
    fun `파일이 없으면 가운데다`() {
        // 이 기능이 생기기 전에 받아 둔 영상. 백필하지 않고 기본값으로 읽는다.
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta(null))
    }

    @Test
    fun `빈 문자열도 가운데다`() {
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta(""))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("   "))
    }

    @Test
    fun `깨진 내용은 가운데로 떨어진다`() {
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("이건 숫자가 아니다"))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("0.5"))
        assertEquals(DEFAULT_PLAYBACK, parsePlaybackMeta("0.5,"))
    }

    @Test
    fun `범위를 벗어난 값은 범위 안으로 당긴다`() {
        assertEquals(VideoPlayback(0f, 1f), parsePlaybackMeta("-2,7"))
    }

    @Test
    fun `앞뒤 공백과 줄바꿈을 견딘다`() {
        assertEquals(VideoPlayback(0.25f, 0.75f), parsePlaybackMeta(" 0.25 , 0.75 \n"))
    }
}
