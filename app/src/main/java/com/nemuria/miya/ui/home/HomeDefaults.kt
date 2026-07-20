package com.nemuria.miya.ui.home

import androidx.annotation.DrawableRes
import com.nemuria.miya.R
import com.nemuria.miya.domain.model.StreamSchedule
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 홈 화면의 로컬 고정 콘텐츠.
 * 추후 서버(themes 문서 등) 연동 시 이 파일의 값을 원격 데이터로 교체한다.
 */
object HomeDefaults {
    val MEETING_START_DATE: LocalDate = LocalDate.of(2024, 10, 25)

    /** D-DAY 카드 목록. */
    val DDAYS = listOf(
        HomeDDay(
            emoji = "🎂",
            title = "미야 생일",
            date = LocalDate.of(2025, 8, 15),
            repeatsYearly = true,
            imageRes = R.drawable.img_dday_birthday,
        ),
        HomeDDay(
            emoji = "🎤",
            title = "3D 라이브",
            date = LocalDate.of(2026, 9, 21),
            repeatsYearly = false,
            imageRes = R.drawable.img_dday_live,
        ),
    )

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

data class HomeDDay(
    val emoji: String,
    val title: String,
    val date: LocalDate,
    /** 생일처럼 매년 반복되는 기념일 여부. */
    val repeatsYearly: Boolean,
    @DrawableRes val imageRes: Int,
)
