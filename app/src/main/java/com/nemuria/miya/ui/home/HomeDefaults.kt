package com.nemuria.miya.ui.home

import com.nemuria.miya.domain.model.StreamSchedule
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 홈 화면의 로컬 고정 콘텐츠.
 */
object HomeDefaults {
    val MEETING_START_DATE: LocalDate = LocalDate.of(2024, 10, 25)

    /** 아직 시작하지 않은 방송 중 가장 가까운 것 하나. */
    fun selectNextBroadcast(
        schedules: List<StreamSchedule>,
        now: LocalDateTime,
    ): StreamSchedule? =
        schedules
            .mapNotNull { schedule ->
                val startTime = schedule.startTime ?: return@mapNotNull null
                schedule to LocalDateTime.of(schedule.date, startTime)
            }
            .filter { (_, dateTime) -> dateTime.isAfter(now) }
            .minByOrNull { (_, dateTime) -> dateTime }
            ?.first
}
