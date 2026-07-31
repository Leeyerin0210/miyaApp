package com.nemuria.miya.domain.model

/** 다시 울릴 시각과, 그때까지 쓴 스누즈 횟수. */
data class SnoozePlan(
    val triggerAtMillis: Long,
    val nextUsedCount: Int,
)

/**
 * 스누즈를 몇 번 더 쓸 수 있는지, 다음에 언제 울릴지 정한다.
 *
 * 알람이 울리는 순간에는 프레임워크에 붙은 코드가 많아 검증이 어렵다. 판정만
 * 여기로 빼서 시각과 횟수를 인자로 받는 순수 함수로 둔다.
 */
object SnoozePolicy {

    /** 앞으로 더 미룰 수 있는 횟수. */
    fun remaining(settings: AppSettings, usedCount: Int): Int {
        if (settings.snoozeMinutes <= 0) return 0
        // 설정에서 횟수를 줄이면 이미 쓴 횟수가 더 클 수 있다. 음수로 내려가지 않게 한다.
        return (settings.snoozeCount - usedCount).coerceAtLeast(0)
    }

    fun canSnooze(settings: AppSettings, usedCount: Int): Boolean = remaining(settings, usedCount) > 0

    /** 미룰 수 없으면 null. */
    fun plan(settings: AppSettings, usedCount: Int, nowMillis: Long): SnoozePlan? {
        if (!canSnooze(settings, usedCount)) return null
        return SnoozePlan(
            triggerAtMillis = nowMillis + settings.snoozeMinutes * 60_000L,
            nextUsedCount = usedCount + 1,
        )
    }
}
