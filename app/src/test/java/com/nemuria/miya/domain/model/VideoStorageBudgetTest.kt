package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 받아 둔 영상이 한도를 넘겼을 때 무엇을 지울지 고르는 규칙.
 *
 * 영상은 한 편이 최대 20MB라 몇 번 고르다 보면 금세 쌓인다. 유저가 정한 한도를
 * 넘으면 **오래 안 쓴 것부터** 지우되, 알람이 지금 쓰는 영상은 절대 건드리지
 * 않는다 — 그걸 지우면 그 알람은 다음 날 아침 기본 알람음으로 울린다.
 */
class VideoStorageBudgetTest {

    private val mb = 1024L * 1024L

    private fun video(id: String, sizeMb: Long, lastUsed: Long) =
        StoredVideo(id = id, sizeBytes = sizeMb * mb, lastUsedMillis = lastUsed)

    @Test
    fun `제한 없음이면 아무것도 지우지 않는다`() {
        val stored = listOf(video("a", 20, 1), video("b", 20, 2))
        assertEquals(emptyList<String>(), VideoStorageBudget.selectEvictable(stored, emptySet(), limitMb = 0))
    }

    @Test
    fun `한도 안이면 아무것도 지우지 않는다`() {
        val stored = listOf(video("a", 20, 1), video("b", 20, 2))
        assertEquals(emptyList<String>(), VideoStorageBudget.selectEvictable(stored, emptySet(), limitMb = 100))
    }

    @Test
    fun `한도를 넘으면 오래 안 쓴 것부터 지운다`() {
        // 총 90MB, 한도 50MB → 40MB어치를 덜어내야 한다.
        val stored = listOf(
            video("최근", 30, lastUsed = 300),
            video("옛날", 30, lastUsed = 100),
            video("중간", 30, lastUsed = 200),
        )
        assertEquals(
            listOf("옛날", "중간"),
            VideoStorageBudget.selectEvictable(stored, emptySet(), limitMb = 50),
        )
    }

    @Test
    fun `한도 아래로 내려가면 거기서 멈춘다`() {
        // 총 90MB, 한도 70MB → 하나만 지우면 60MB로 충분하다.
        val stored = listOf(
            video("최근", 30, lastUsed = 300),
            video("옛날", 30, lastUsed = 100),
            video("중간", 30, lastUsed = 200),
        )
        assertEquals(
            listOf("옛날"),
            VideoStorageBudget.selectEvictable(stored, emptySet(), limitMb = 70),
        )
    }

    @Test
    fun `알람이 쓰는 영상은 가장 오래됐어도 지우지 않는다`() {
        val stored = listOf(
            video("알람이쓰는것", 30, lastUsed = 1),
            video("안쓰는것", 30, lastUsed = 500),
        )
        assertEquals(
            listOf("안쓰는것"),
            VideoStorageBudget.selectEvictable(stored, setOf("알람이쓰는것"), limitMb = 40),
        )
    }

    @Test
    fun `알람이 쓰는 것만으로 한도를 넘으면 지울 수 있는 것까지만 지운다`() {
        // 알람이 60MB를 쓰고 있는데 한도가 40MB다. 더 줄일 방법이 없다 —
        // 알람을 망가뜨리느니 한도를 넘긴 채로 둔다.
        val stored = listOf(
            video("알람1", 30, lastUsed = 1),
            video("알람2", 30, lastUsed = 2),
            video("여분", 10, lastUsed = 3),
        )
        assertEquals(
            listOf("여분"),
            VideoStorageBudget.selectEvictable(stored, setOf("알람1", "알람2"), limitMb = 40),
        )
    }

    @Test
    fun `받아 둔 것이 없으면 지울 것도 없다`() {
        assertEquals(
            emptyList<String>(),
            VideoStorageBudget.selectEvictable(emptyList(), emptySet(), limitMb = 40),
        )
    }
}
