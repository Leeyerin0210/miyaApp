package com.nemuria.miya.ui.alarm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ByteArrayMediaDataSourceTest {

    private val data = ByteArray(10) { it.toByte() }
    private val source = ByteArrayMediaDataSource(data)

    @Test
    fun `전체 크기를 알려준다`() {
        assertEquals(10L, source.size)
    }

    @Test
    fun `처음부터 읽는다`() {
        val buffer = ByteArray(4)
        assertEquals(4, source.readAt(0, buffer, 0, 4))
        assertArrayEquals(byteArrayOf(0, 1, 2, 3), buffer)
    }

    @Test
    fun `임의 위치에서 읽는다`() {
        // 영상 컨테이너 파싱은 탐색을 요구하므로 이게 핵심이다.
        val buffer = ByteArray(3)
        assertEquals(3, source.readAt(5, buffer, 0, 3))
        assertArrayEquals(byteArrayOf(5, 6, 7), buffer)
    }

    @Test
    fun `끝에 걸치면 남은 만큼만 읽는다`() {
        val buffer = ByteArray(8)
        assertEquals(2, source.readAt(8, buffer, 0, 8))
        assertEquals(8.toByte(), buffer[0])
        assertEquals(9.toByte(), buffer[1])
    }

    @Test
    fun `끝을 넘어서면 EOF를 알린다`() {
        assertEquals(-1, source.readAt(10, ByteArray(4), 0, 4))
        assertEquals(-1, source.readAt(99, ByteArray(4), 0, 4))
    }

    @Test
    fun `버퍼 오프셋을 존중한다`() {
        val buffer = ByteArray(6)
        assertEquals(2, source.readAt(0, buffer, 2, 2))
        assertArrayEquals(byteArrayOf(0, 0, 0, 1, 0, 0), buffer)
    }
}
