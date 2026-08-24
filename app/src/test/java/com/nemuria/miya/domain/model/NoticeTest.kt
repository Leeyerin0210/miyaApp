package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class NoticeTest {

    private fun notice(id: String, pinned: Boolean, epochSec: Long) = Notice(
        id = id,
        title = id,
        body = "",
        createdAt = Instant.ofEpochSecond(epochSec),
        pinned = pinned,
    )

    @Test
    fun `고정한 공지가 먼저 온다`() {
        val sorted = sortNotices(
            listOf(
                notice("최신", pinned = false, epochSec = 300),
                notice("고정", pinned = true, epochSec = 100),
            ),
        )

        assertEquals(listOf("고정", "최신"), sorted.map { it.id })
    }

    @Test
    fun `고정끼리도 최신순이다`() {
        val sorted = sortNotices(
            listOf(
                notice("고정_옛것", pinned = true, epochSec = 100),
                notice("고정_새것", pinned = true, epochSec = 200),
            ),
        )

        assertEquals(listOf("고정_새것", "고정_옛것"), sorted.map { it.id })
    }

    @Test
    fun `고정이 없으면 그냥 최신순이다`() {
        val sorted = sortNotices(
            listOf(
                notice("가운데", pinned = false, epochSec = 200),
                notice("옛것", pinned = false, epochSec = 100),
                notice("새것", pinned = false, epochSec = 300),
            ),
        )

        assertEquals(listOf("새것", "가운데", "옛것"), sorted.map { it.id })
    }

    @Test
    fun `빈 목록은 빈 목록이다`() {
        assertEquals(emptyList<Notice>(), sortNotices(emptyList()))
    }

    @Test
    fun `원본을 건드리지 않는다`() {
        // 스냅샷에서 받은 목록을 그대로 넘기는 자리라, 정렬이 원본을 뒤집으면
        // 호출자가 들고 있던 목록까지 바뀐다.
        val original = listOf(
            notice("나중", pinned = false, epochSec = 100),
            notice("먼저", pinned = true, epochSec = 50),
        )

        sortNotices(original)

        assertEquals(listOf("나중", "먼저"), original.map { it.id })
    }
}
