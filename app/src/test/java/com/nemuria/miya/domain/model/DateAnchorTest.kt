package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateAnchorTest {
    private val firstRun = LocalDate.of(2026, 12, 10)
    private val custom = LocalDate.of(2025, 1, 2)
    private val follow = LocalDate.of(2025, 8, 3)

    @Test fun `아무것도 없으면 첫 실행일`() {
        assertEquals(
            DateAnchor(firstRun, DateSource.FIRST_RUN),
            resolveAnchor(firstRun, null, useFollow = false, followDate = null),
        )
    }

    @Test fun `직접 고른 날짜가 팔로우보다 우선`() {
        assertEquals(
            DateAnchor(custom, DateSource.CUSTOM),
            resolveAnchor(firstRun, custom, useFollow = true, followDate = follow),
        )
    }

    @Test fun `팔로우를 쓰기로 했으면 팔로우 날짜`() {
        assertEquals(
            DateAnchor(follow, DateSource.FOLLOW),
            resolveAnchor(firstRun, null, useFollow = true, followDate = follow),
        )
    }

    @Test fun `팔로우를 쓰기로 했어도 날짜를 모르면 첫 실행일`() {
        assertEquals(
            DateAnchor(firstRun, DateSource.FIRST_RUN),
            resolveAnchor(firstRun, null, useFollow = true, followDate = null),
        )
    }

    @Test fun `팔로우 날짜가 있어도 쓰기로 하지 않았으면 첫 실행일`() {
        assertEquals(
            DateAnchor(firstRun, DateSource.FIRST_RUN),
            resolveAnchor(firstRun, null, useFollow = false, followDate = follow),
        )
    }

    @Test fun `직접 고른 날짜가 있으면 팔로우 제안을 하지 않는다`() {
        assertFalse(shouldOfferFollow(custom, useFollow = false, followDate = follow, alreadyAsked = false))
    }

    @Test fun `이미 물었으면 다시 묻지 않는다`() {
        assertFalse(shouldOfferFollow(null, useFollow = false, followDate = follow, alreadyAsked = true))
    }

    @Test fun `팔로우 날짜가 있고 안 물었으면 제안한다`() {
        assertTrue(shouldOfferFollow(null, useFollow = false, followDate = follow, alreadyAsked = false))
    }

    @Test fun `팔로우 날짜를 모르면 제안하지 않는다`() {
        assertFalse(shouldOfferFollow(null, useFollow = false, followDate = null, alreadyAsked = false))
    }

    @Test fun `이미 팔로우 날짜를 쓰는 중이면 제안하지 않는다`() {
        assertFalse(shouldOfferFollow(null, useFollow = true, followDate = follow, alreadyAsked = false))
    }

    @Test fun `첫 실행한 날은 1일째`() {
        assertEquals(1L, daysSince(firstRun, firstRun))
        assertEquals(2L, daysSince(firstRun, firstRun.plusDays(1)))
        assertEquals(129L, daysSince(LocalDate.of(2025, 8, 3), LocalDate.of(2025, 12, 9)))
    }

    @Test fun `공백 날짜시간 형식`() {
        assertEquals(LocalDate.of(2025, 8, 3), parseFollowDate("2025-08-03 14:05:09"))
    }

    @Test fun `ISO 형식은 오프셋이 없으면 KST로 본다`() {
        assertEquals(LocalDate.of(2025, 8, 3), parseFollowDate("2025-08-03T23:59:59"))
        assertEquals(LocalDate.of(2025, 8, 3), parseFollowDate("2025-08-03T23:59:59.123"))
    }

    @Test fun `오프셋이 있으면 KST 날짜로 바꾼다`() {
        // UTC 15:30은 KST로 다음 날 00:30
        assertEquals(LocalDate.of(2025, 8, 4), parseFollowDate("2025-08-03T15:30:00Z"))
        assertEquals(LocalDate.of(2025, 8, 4), parseFollowDate("2025-08-03T15:30:00.000+00:00"))
        assertEquals(LocalDate.of(2025, 8, 3), parseFollowDate("2025-08-03T09:00:00+09:00"))
    }

    @Test fun `날짜만 있는 형식`() {
        assertEquals(LocalDate.of(2025, 8, 3), parseFollowDate("2025-08-03"))
    }

    @Test fun `알 수 없는 값은 null`() {
        assertNull(parseFollowDate(null))
        assertNull(parseFollowDate(""))
        assertNull(parseFollowDate("어제"))
        assertNull(parseFollowDate("2025/08/03"))
        assertNull(parseFollowDate("2025-13-40"))
    }
}
