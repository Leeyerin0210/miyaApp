package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 알람 볼륨을 재생 배율로 옮기는 규칙.
 *
 * 목소리 알람과 영상 알람이 이 값을 함께 쓴다. 한쪽에만 적용되면 같은 설정으로
 * 알람 종류에 따라 소리 크기가 달라진다.
 */
class AlarmVolumeTest {

    @Test
    fun `퍼센트를 그대로 배율로 옮긴다`() {
        assertEquals(0.8f, AppSettings(alarmVolume = 80).volumeScale, 0.0001f)
        assertEquals(0.2f, AppSettings(alarmVolume = 20).volumeScale, 0.0001f)
    }

    @Test
    fun `양 끝은 무음과 최대다`() {
        assertEquals(0f, AppSettings(alarmVolume = 0).volumeScale, 0.0001f)
        assertEquals(1f, AppSettings(alarmVolume = 100).volumeScale, 0.0001f)
    }

    @Test
    fun `범위 밖 값이 들어와도 배율은 0과 1 사이다`() {
        // DB에 옛 값이 남아 있거나 설정 화면 밖에서 들어올 수 있다.
        assertEquals(0f, AppSettings(alarmVolume = -30).volumeScale, 0.0001f)
        assertEquals(1f, AppSettings(alarmVolume = 500).volumeScale, 0.0001f)
    }
}
