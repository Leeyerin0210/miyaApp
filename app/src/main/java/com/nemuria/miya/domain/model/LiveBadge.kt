package com.nemuria.miya.domain.model

/** 서버가 `liveStatus/miya`에 적어 둔 방송 상태. [status]는 "OPEN" 또는 "CLOSE". */
data class LiveSnapshot(val status: String, val checkedAtMillis: Long)

/** 홈 LIVE 배지를 켤지 정한다. */
object LiveBadge {
    /** 서버 점검이 이보다 오래 멈췄으면 마지막 값을 믿지 않는다. */
    const val STALE_MILLIS = 5 * 60_000L

    fun isLive(s: LiveSnapshot?, nowMillis: Long): Boolean =
        s != null && s.status == "OPEN" && nowMillis - s.checkedAtMillis <= STALE_MILLIS
}
