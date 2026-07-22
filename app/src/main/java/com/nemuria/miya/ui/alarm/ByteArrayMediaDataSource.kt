package com.nemuria.miya.ui.alarm

import android.media.MediaDataSource

/**
 * 메모리에 있는 바이트 배열을 MediaPlayer에 그대로 물린다.
 *
 * 복호화한 미디어를 디스크에 쓰지 않기 위한 것이다. 파이프(ParcelFileDescriptor)는
 * lseek을 지원하지 않아 컨테이너 파싱에 탐색이 필요한 영상에는 쓸 수 없으므로,
 * 임의 위치 읽기가 가능한 이 방식을 쓴다.
 */
class ByteArrayMediaDataSource(private val data: ByteArray) : MediaDataSource() {

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= data.size) return -1
        val remaining = (data.size - position).toInt()
        val length = minOf(size, remaining)
        System.arraycopy(data, position.toInt(), buffer, offset, length)
        return length
    }

    override fun getSize(): Long = data.size.toLong()

    override fun close() = Unit
}
