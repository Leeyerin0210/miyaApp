package com.nemuria.miya.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriberLockTest {

    @Test fun `공개 테마는 익명도 열린다`() = assertTrue(SubscriberLock.isUnlocked(0, null))

    @Test fun `잠긴 테마는 익명에게 닫힌다`() = assertFalse(SubscriberLock.isUnlocked(3, null))

    @Test fun `개월수가 같으면 열린다`() = assertTrue(SubscriberLock.isUnlocked(3, 3))

    @Test fun `개월수가 모자라면 닫힌다`() = assertFalse(SubscriberLock.isUnlocked(3, 2))

    @Test fun `로그인했지만 구독하지 않은 사람은 잠긴 테마가 닫힌다`() =
        assertFalse(SubscriberLock.isUnlocked(1, 0))

    @Test fun `표지가 없으면 메인 이미지를 쓴다`() {
        val theme = Theme(id = "t", name = "n", imageUrl = "main.png")
        assertEquals("main.png", theme.galleryImageUrl())
    }

    @Test fun `표지가 있으면 표지를 쓴다`() {
        val theme = Theme(id = "t", name = "n", imageUrl = "main.png", coverUrl = "cover.png")
        assertEquals("cover.png", theme.galleryImageUrl())
    }
}

class SubscriberLockResolvedTest {
    @Test fun `상태를 모르면 잠긴 테마도 연다`() =
        assertTrue(SubscriberLock.isUnlocked(3, Entitlement(true, null, "c", resolved = false)))

    @Test fun `상태를 알면 개월수로 판정한다`() {
        assertFalse(SubscriberLock.isUnlocked(3, Entitlement(true, 1, "c")))
        assertTrue(SubscriberLock.isUnlocked(3, Entitlement(true, 3, "c")))
    }

    @Test fun `잠긴 테마 시트는 표지만 쓴다`() {
        assertEquals("c", Theme("t", "t", imageUrl = "m", coverUrl = "c").sheetImageUrl(isLocked = true))
        assertNull(Theme("t", "t", imageUrl = "m").sheetImageUrl(isLocked = true))
    }

    @Test fun `열린 테마 시트는 메인 이미지를 먼저 쓴다`() {
        assertEquals("m", Theme("t", "t", imageUrl = "m", coverUrl = "c").sheetImageUrl(isLocked = false))
        assertEquals("c", Theme("t", "t", coverUrl = "c").sheetImageUrl(isLocked = false))
    }
}
