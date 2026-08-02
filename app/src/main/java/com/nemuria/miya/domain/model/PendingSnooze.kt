package com.nemuria.miya.domain.model

/**
 * 미뤄둔 알람 하나.
 *
 * AlarmManager의 예약은 재부팅하면 사라진다. 알람 목록은 DB에 있어 되살릴 수
 * 있지만 스누즈는 어디에도 없어, 미뤄놓고 자는 사이 기기가 재시작되면 그대로
 * 지나갔다. 다시 예약하는 데 필요한 것만 기기에 남긴다.
 *
 * 영상 id는 담지 않는다. 울릴 때 [MiyaAlarm]에서 다시 읽는 쪽이 최신이다.
 */
data class PendingSnooze(
    val alarmId: Int,
    val triggerAtMillis: Long,
    val voiceId: String,
    val title: String,
    val usedCount: Int,
)

/**
 * 재부팅 뒤 미뤄둔 알람을 어떻게 할지 정한다.
 *
 * 부팅에 걸린 시간만큼 예정보다 늦어져 있을 수 있다. 시각이 지났다고 버리면
 * 깨워 달라고 한 사람이 안 깨어나고, 아무 때나 울리면 몇 시간 뒤에 뜬금없이
 * 울린다. 그 사이를 가른다.
 */
object SnoozeRestore {

    /**
     * 지났어도 이만큼 안쪽이면 지금 울린다.
     *
     * 재부팅은 대개 1~2분이다. 5분은 그 위로 여유를 둔 값이고, 흔한 스누즈 간격
     * 보다 짧아 다음 회차를 앞당겨 덮치지 않는다.
     */
    const val LATE_GRACE_MILLIS: Long = 5 * 60_000L

    /** 이 스누즈를 언제 울릴지. 너무 늦어 버릴 것이면 null. */
    fun triggerAfterBoot(snooze: PendingSnooze, nowMillis: Long): Long? {
        if (snooze.triggerAtMillis > nowMillis) return snooze.triggerAtMillis
        val lateBy = nowMillis - snooze.triggerAtMillis
        return if (lateBy <= LATE_GRACE_MILLIS) nowMillis else null
    }
}
