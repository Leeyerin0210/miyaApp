package com.nemuria.miya.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {

    private val v3 = AppUpdateInfo(versionCode = 3, versionName = "1.2.0", apkUrl = "https://x", sha256 = "ab")

    @Test
    fun `서버 버전이 더 새로우면 묻는다`() {
        assertTrue(shouldOfferUpdate(v3, installedVersionCode = 2, dismissedVersionCode = null))
    }

    @Test
    fun `같거나 낮은 버전은 묻지 않는다`() {
        assertFalse(shouldOfferUpdate(v3, installedVersionCode = 3, dismissedVersionCode = null))
        assertFalse(shouldOfferUpdate(v3, installedVersionCode = 4, dismissedVersionCode = null))
        assertFalse(shouldOfferUpdate(null, installedVersionCode = 1, dismissedVersionCode = null))
    }

    @Test
    fun `나중에로 넘긴 버전은 다시 묻지 않지만 더 새 버전은 묻는다`() {
        assertFalse(shouldOfferUpdate(v3, installedVersionCode = 2, dismissedVersionCode = 3))
        assertTrue(shouldOfferUpdate(v3, installedVersionCode = 2, dismissedVersionCode = 2))
    }

    @Test
    fun `필수 업데이트는 넘겼어도 다시 묻는다`() {
        assertTrue(shouldOfferUpdate(v3.copy(required = true), installedVersionCode = 2, dismissedVersionCode = 3))
    }

    @Test
    fun `파일 주소나 해시가 비어 있으면 묻지 않는다`() {
        assertFalse(shouldOfferUpdate(v3.copy(apkUrl = ""), installedVersionCode = 2, dismissedVersionCode = null))
        assertFalse(shouldOfferUpdate(v3.copy(sha256 = ""), installedVersionCode = 2, dismissedVersionCode = null))
    }
}
