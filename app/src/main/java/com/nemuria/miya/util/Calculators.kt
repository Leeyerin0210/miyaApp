package com.nemuria.miya.util

import com.nemuria.miya.domain.model.MiyaAlarm
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object AlarmCalculator {
    fun calculateNextAlarmTime(
        alarm: MiyaAlarm,
        now: LocalDateTime,
    ): Long {
        val targetTime = alarm.time

        // 특정 날짜가 지정된 일회성 알람 처리
        if (alarm.date != null) {
            val nextAlarm = LocalDateTime.of(alarm.date, targetTime)
            if (nextAlarm.isAfter(now)) {
                return nextAlarm.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
            return 0L
        }

        // 반복 요일이 없는 경우 (오늘/내일 일회성)
        if (alarm.repeatDays.isEmpty()) {
            var nextAlarm = LocalDateTime.of(now.toLocalDate(), targetTime)
            if (nextAlarm.isBefore(now)) {
                nextAlarm = nextAlarm.plusDays(1)
            }
            return nextAlarm.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }

        // 반복 요일이 있는 경우
        var nextAlarm = LocalDateTime.of(now.toLocalDate(), targetTime)

        // 현재 시점 이후의 가장 빠른 요일 찾기
        for (i in 0..7) {
            val candidate = nextAlarm.plusDays(i.toLong())
            if (alarm.repeatDays.contains(candidate.dayOfWeek)) {
                if (candidate.isAfter(now)) {
                    return candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
        }

        return 0L // 발생할 수 없는 상황 (기본값)
    }
}

object DDayCalculator {
    /** 제목에 쓰는 회차 치환 토큰. */
    const val OCCURRENCE_TOKEN = "{n}"

    fun getDaysSince(
        startDate: LocalDate,
        today: LocalDate,
    ): Long = ChronoUnit.DAYS.between(startDate, today) + 1

    /**
     * 다음에 이 기념일이 오는 날.
     *
     * 오늘이 바로 그 날이면 오늘을 돌려준다. 예전에는 당일도 내년으로 넘겨서
     * 정작 축하해야 하는 날에 D-365가 떴다.
     */
    fun nextOccurrence(
        date: LocalDate,
        repeatsYearly: Boolean,
        today: LocalDate,
    ): LocalDate {
        if (!repeatsYearly) return date
        // 윤년 2/29는 평년에 2/28로 내려앉는다. LocalDate.withYear의 기본 동작이다.
        val thisYear = date.withYear(today.year)
        return if (thisYear.isBefore(today)) thisYear.plusYears(1) else thisYear
    }

    fun getDaysUntil(
        targetDate: LocalDate,
        today: LocalDate,
    ): Long = ChronoUnit.DAYS.between(
        today,
        nextOccurrence(targetDate, repeatsYearly = true, today = today),
    )

    /**
     * 몇 번째 기념일인지. 셀 수 없으면 null.
     *
     * 0 이하도 null로 본다. "0주년"이 뜨는 것보다 토큰이 사라지는 편이 낫다.
     */
    fun occurrenceNumber(
        next: LocalDate,
        baseYear: Int?,
        repeatsYearly: Boolean,
    ): Int? {
        if (!repeatsYearly || baseYear == null) return null
        val n = next.year - baseYear
        return if (n > 0) n else null
    }

    /**
     * 제목의 토큰을 회차로 바꾼다.
     *
     * 회차가 없으면 토큰을 지운다. "미야의 {n}주년"이 "미야의 주년"이 되어 어색할
     * 수 있지만, 토큰을 그대로 노출하는 것보다는 낫다. 관리자 웹 미리보기가 저장
     * 전에 이 문장을 그대로 보여준다.
     */
    fun applyOccurrenceToken(
        title: String,
        n: Int?,
    ): String {
        if (!title.contains(OCCURRENCE_TOKEN)) return title
        return title.replace(OCCURRENCE_TOKEN, n?.toString() ?: "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }
}
