package com.nemuria.miya.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/** 홈 "함께한 날"을 어디서부터 셀지, 그 날짜가 어디서 왔는지. */
enum class DateSource { FIRST_RUN, FOLLOW, CUSTOM }

data class DateAnchor(val date: LocalDate, val source: DateSource)

/** 직접 고른 날짜가 먼저, 그다음 팔로우 날짜(쓰기로 했고 알 때), 아니면 첫 실행일. */
fun resolveAnchor(
    firstRun: LocalDate,
    custom: LocalDate?,
    useFollow: Boolean,
    followDate: LocalDate?,
): DateAnchor = when {
    custom != null -> DateAnchor(custom, DateSource.CUSTOM)
    useFollow && followDate != null -> DateAnchor(followDate, DateSource.FOLLOW)
    else -> DateAnchor(firstRun, DateSource.FIRST_RUN)
}

/** 팔로우 날짜로 바꿀지 한 번 묻는다. 직접 고른 날짜는 덮어쓰지 않는다. */
fun shouldOfferFollow(
    custom: LocalDate?,
    useFollow: Boolean,
    followDate: LocalDate?,
    alreadyAsked: Boolean,
): Boolean = custom == null && !useFollow && followDate != null && !alreadyAsked

/** 기준일부터 오늘까지 함께한 날수. 기준일 당일이 1일째다. */
fun daysSince(anchor: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(anchor, today) + 1

private val KST: ZoneId = ZoneId.of("Asia/Seoul")
private val SPACE_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/**
 * 서버가 준 치지직 `createdDate` 문자열을 KST 날짜로 바꾼다. 형식이 문서에 없어 셋을 받는다.
 * - "yyyy-MM-dd HH:mm:ss" (KST로 본다)
 * - "yyyy-MM-dd'T'HH:mm:ss[.SSS][XXX]" (오프셋이 있으면 KST로 환산, 없으면 KST로 본다)
 * - "yyyy-MM-dd"
 * 그 밖의 값은 null.
 */
fun parseFollowDate(raw: String?): LocalDate? {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty()) return null
    return try {
        when {
            s.length == 10 -> LocalDate.parse(s)
            s.contains('T') -> {
                // 오프셋은 끝의 Z 또는 ±hh:mm
                if (Regex("(Z|[+-]\\d{2}:\\d{2})$").containsMatchIn(s)) {
                    OffsetDateTime.parse(s).atZoneSameInstant(KST).toLocalDate()
                } else {
                    LocalDateTime.parse(s).toLocalDate()
                }
            }
            else -> LocalDateTime.parse(s, SPACE_DATE_TIME).toLocalDate()
        }
    } catch (_: DateTimeParseException) {
        null
    }
}
