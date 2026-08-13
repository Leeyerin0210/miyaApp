package com.nemuria.miya.ui.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoCropTest {

    @Test
    fun `가로 영상을 세로 화면에 채우면 좌우가 잘린다`() {
        // 1600×800(2:1) 영상을 400×800(1:2) 화면에. 세로를 맞추면 배율 1.0.
        val placement = placeVideo(1600, 800, 400, 800, 0.5f, 0.5f)

        assertEquals(1600, placement.width)
        assertEquals(800, placement.height)
        // 초점(폭의 절반=800)이 화면 중앙(200)에 오도록 밀면 -600.
        assertEquals(-600, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `초점을 왼쪽 끝에 찍어도 왼쪽에 여백이 생기지 않는다`() {
        val placement = placeVideo(1600, 800, 400, 800, 0f, 0.5f)

        // 초점을 그대로 중앙에 두면 offsetX가 +200이 되어 왼쪽이 비어 버린다.
        // 0으로 밀어붙여 화면을 계속 덮는다.
        assertEquals(0, placement.offsetX)
    }

    @Test
    fun `초점을 오른쪽 끝에 찍어도 오른쪽에 여백이 생기지 않는다`() {
        val placement = placeVideo(1600, 800, 400, 800, 1f, 0.5f)

        // 표시폭 1600, 화면폭 400이므로 가장 왼쪽으로 밀 수 있는 값은 -1200.
        assertEquals(-1200, placement.offsetX)
    }

    @Test
    fun `초점을 옮기면 그만큼 따라 움직인다`() {
        val placement = placeVideo(1600, 800, 400, 800, 0.25f, 0.5f)

        // 초점 위치 = 0.25 × 1600 = 400. 화면 중앙 200에 오려면 -200.
        assertEquals(-200, placement.offsetX)
    }

    @Test
    fun `세로 영상을 가로 화면에 채우면 위아래가 잘린다`() {
        // 펼친 폴드(4:3에 가까운 800×600)에 세로 영상.
        val placement = placeVideo(800, 1600, 800, 600, 0.5f, 0.5f)

        assertEquals(800, placement.width)
        assertEquals(1600, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(-500, placement.offsetY)
    }

    @Test
    fun `비율이 같으면 밀지 않는다`() {
        val placement = placeVideo(800, 1600, 400, 800, 0.5f, 0.5f)

        assertEquals(400, placement.width)
        assertEquals(800, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `영상 크기를 모르면 화면을 그대로 채운다`() {
        // MediaPlayer가 아직 크기를 알려 주지 않은 상태. 크롭을 포기하고
        // 재생을 지킨다 — 알람이 안 울리는 것이 최악이다.
        val placement = placeVideo(0, 0, 400, 800, 0.5f, 0.5f)

        assertEquals(400, placement.width)
        assertEquals(800, placement.height)
        assertEquals(0, placement.offsetX)
        assertEquals(0, placement.offsetY)
    }

    @Test
    fun `범위를 벗어난 초점은 범위 안으로 당긴다`() {
        val low = placeVideo(1600, 800, 400, 800, -3f, 0.5f)
        val high = placeVideo(1600, 800, 400, 800, 4f, 0.5f)

        assertEquals(placeVideo(1600, 800, 400, 800, 0f, 0.5f).offsetX, low.offsetX)
        assertEquals(placeVideo(1600, 800, 400, 800, 1f, 0.5f).offsetX, high.offsetX)
    }
}
