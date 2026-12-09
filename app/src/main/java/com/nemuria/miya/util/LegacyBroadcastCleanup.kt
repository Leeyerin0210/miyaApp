package com.nemuria.miya.util

/**
 * 업데이트 전 버전이 예약해 둔 편성표 정각 알람을 한 번 걷어낸다.
 * 이제 방송 알림은 푸시로 오므로 남은 예약은 중복 알림만 만든다.
 */
class LegacyBroadcastCleanup(
    private val readIds: () -> Set<String>,
    private val clearIds: () -> Unit,
    private val cancel: (requestCode: Int) -> Unit,
) {
    /** 취소한 개수를 돌려준다. 남은 예약이 없으면 아무것도 하지 않는다. */
    fun run(): Int {
        val ids = readIds()
        if (ids.isEmpty()) return 0
        ids.forEach { cancel(it.hashCode()) }
        clearIds()
        return ids.size
    }
}
