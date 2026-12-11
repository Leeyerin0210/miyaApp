package com.nemuria.miya.domain.model

import java.time.LocalDateTime

/**
 * 알람이 다음에 울릴 시각을 정한다.
 *
 * 예약(AlarmScheduler)과 발동 후 재예약(AlarmReceiver)이 각각 같은 계산을 따로
 * 들고 있었다. 규칙이 갈라지면 한쪽만 고쳐진 채 남으므로 여기 한 곳에 둔다.
 *
 * 알람이 울리는 순간에는 프레임워크에 붙은 코드가 많아 검증이 어렵다. [now]를
 * 인자로 받는 순수 함수로 두어 시간대·자정 경계를 테스트로 못 박는다.
 */
object AlarmTimes {

    /** 요일 반복은 오늘부터 7일 안에 반드시 걸린다. 하루를 더 봐서 경계를 남기지 않는다. */
    private const val LOOKAHEAD_DAYS = 8

    /**
     * [now] 이후 처음 울릴 시각. 다시 울릴 일이 없으면 null.
     *
     * - 날짜가 박힌 알람: 그 시각이 지났으면 null(한 번 울리고 끝난다).
     * - 요일 반복 알람: 오늘부터 훑어 [now]보다 뒤인 첫 해당 요일.
     * - 둘 다 없는 옛 알람: 오늘 시각이 지났으면 내일.
     */
    fun nextTrigger(alarm: MiyaAlarm, now: LocalDateTime): LocalDateTime? {
        if (alarm.date != null) {
            val at = LocalDateTime.of(alarm.date, alarm.time)
            return if (at.isAfter(now)) at else null
        }

        if (alarm.repeatDays.isEmpty()) {
            val today = LocalDateTime.of(now.toLocalDate(), alarm.time)
            return if (today.isAfter(now)) today else today.plusDays(1)
        }

        var candidate = LocalDateTime.of(now.toLocalDate(), alarm.time)
        repeat(LOOKAHEAD_DAYS) {
            if (candidate.isAfter(now) && alarm.repeatDays.contains(candidate.dayOfWeek)) {
                return candidate
            }
            candidate = candidate.plusDays(1)
        }
        return null
    }

    /**
     * 날짜가 지난 일회성 알람을 다시 켤 때 쓸 날짜로 옮긴다.
     *
     * 그 시각이 오늘 아직 남았으면 오늘, 지났으면 내일이다. 지난 날짜 그대로는
     * 예약이 잡히지 않아, 예전에는 스위치를 켜도 "이미 지난 알람" 안내만 뜨고
     * 꺼진 채로 남았다. 켜는 사람은 같은 시각에 다시 울리기를 바라는 것이다.
     *
     * 아직 울릴 날짜가 남았거나, 요일 반복이거나, 날짜가 없는 알람은 그대로 돌려준다.
     */
    fun reviveExpired(alarm: MiyaAlarm, now: LocalDateTime): MiyaAlarm {
        if (alarm.date == null || alarm.repeatDays.isNotEmpty()) return alarm
        if (nextTrigger(alarm, now) != null) return alarm
        val today = LocalDateTime.of(now.toLocalDate(), alarm.time)
        val date = if (today.isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return alarm.copy(date = date)
    }
}
