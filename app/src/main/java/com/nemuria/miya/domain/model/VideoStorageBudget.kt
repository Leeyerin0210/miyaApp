package com.nemuria.miya.domain.model

/**
 * 기기에 받아 둔 영상 하나.
 *
 * [lastUsedMillis]는 마지막으로 쓴 시각이다 — 받은 때, 그리고 알람이 울리며
 * 재생한 때 갱신된다.
 */
data class StoredVideo(
    val id: String,
    val sizeBytes: Long,
    val lastUsedMillis: Long,
)

/** 영상 보관 한도 선택지(MB). 0은 제한 없음. */
val VideoLimitMbOptions = listOf(0, 100, 300, 500)

/**
 * 받아 둔 영상이 한도를 넘겼을 때 무엇을 지울지 고른다.
 *
 * 영상은 한 편이 최대 20MB다. 알람을 만들며 이것저것 골라 보면 금세 쌓이는데,
 * 지우는 길이 없으면 기기 저장소를 계속 먹는다. 그렇다고 아무거나 지울 수는
 * 없다 — 알람이 쓰는 영상을 지우면 그 알람은 다음 날 아침 기본 알람음으로
 * 울리고, 유저는 이유를 알 수 없다.
 *
 * 그래서 두 가지를 지킨다. 알람이 쓰는 것은 건드리지 않고, 나머지 중에서 **오래
 * 안 쓴 것부터** 한도 아래로 내려갈 만큼만 지운다.
 *
 * 판정만 여기 순수 함수로 둔다. 실제 파일을 지우는 일은 저장소가 한다.
 */
object VideoStorageBudget {

    fun bytesOf(limitMb: Int): Long = limitMb.toLong() * 1024L * 1024L

    /**
     * 지울 영상 id. 지울 것이 없으면 빈 목록.
     *
     * @param inUseIds 알람이 쓰는 영상. 한도 계산에는 들어가지만 지우지는 않는다.
     * @param limitMb 유저가 정한 한도. 0 이하면 제한을 두지 않는다.
     */
    fun selectEvictable(
        stored: List<StoredVideo>,
        inUseIds: Set<String>,
        limitMb: Int,
    ): List<String> {
        if (limitMb <= 0) return emptyList()

        val limitBytes = bytesOf(limitMb)
        var total = stored.sumOf { it.sizeBytes }
        if (total <= limitBytes) return emptyList()

        val evicted = mutableListOf<String>()
        stored
            .filterNot { it.id in inUseIds }
            .sortedBy { it.lastUsedMillis }
            .forEach { video ->
                if (total <= limitBytes) return@forEach
                evicted.add(video.id)
                total -= video.sizeBytes
            }
        return evicted
    }
}
