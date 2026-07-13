package com.nemuria.miya.util

import com.nemuria.miya.domain.model.DndWindow
import java.time.LocalDateTime

/**
 * 요일별 방해금지 창(자정 넘김 지원) 판정.
 */
object DndChecker {

    /** [t] 시각이 [windows] 중 하나에라도 걸리면 true. */
    fun isBlocked(t: LocalDateTime, windows: List<DndWindow>): Boolean {
        val byDay = windows.filter { it.enabled }.associateBy { it.dayOfWeek }

        val todayWindow = byDay[t.dayOfWeek.value]
        if (todayWindow != null && isWithin(t, t.toLocalDate(), todayWindow)) return true

        val yesterday = t.minusDays(1)
        val yesterdayWindow = byDay[yesterday.dayOfWeek.value]
        if (yesterdayWindow != null && isCrossMidnight(yesterdayWindow) &&
            isWithin(t, yesterday.toLocalDate(), yesterdayWindow)
        ) {
            return true
        }

        return false
    }

    private fun isCrossMidnight(w: DndWindow) = w.endMinute <= w.startMinute

    private fun isWithin(t: LocalDateTime, windowDate: java.time.LocalDate, w: DndWindow): Boolean {
        val start = windowDate.atStartOfDay().plusMinutes(w.startMinute.toLong())
        val end = if (isCrossMidnight(w)) {
            windowDate.plusDays(1).atStartOfDay().plusMinutes(w.endMinute.toLong())
        } else {
            windowDate.atStartOfDay().plusMinutes(w.endMinute.toLong())
        }
        return !t.isBefore(start) && t.isBefore(end)
    }
}
