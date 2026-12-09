package com.nemuria.miya.data.push

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShouldSkipReconcileTest {

    @Test
    fun `한 번도 켠 적 없이 끄기면 건너뛴다`() {
        assertTrue(shouldSkipReconcile(enabled = false, wanted = null, synced = false))
        assertTrue(shouldSkipReconcile(enabled = false, wanted = null, synced = true))
    }

    @Test
    fun `이미 끄기를 마쳤으면 건너뛴다`() {
        assertTrue(shouldSkipReconcile(enabled = false, wanted = false, synced = true))
    }

    @Test
    fun `끄기를 마치지 못했으면 다시 시도한다`() {
        assertFalse(shouldSkipReconcile(enabled = false, wanted = false, synced = false))
    }

    @Test
    fun `켜져 있다가 끄면 구독을 푼다`() {
        assertFalse(shouldSkipReconcile(enabled = false, wanted = true, synced = true))
        assertFalse(shouldSkipReconcile(enabled = false, wanted = true, synced = false))
    }

    @Test
    fun `켜기는 기록과 상관없이 늘 맞춘다`() {
        assertFalse(shouldSkipReconcile(enabled = true, wanted = null, synced = false))
        assertFalse(shouldSkipReconcile(enabled = true, wanted = true, synced = true))
        assertFalse(shouldSkipReconcile(enabled = true, wanted = true, synced = false))
        assertFalse(shouldSkipReconcile(enabled = true, wanted = false, synced = true))
    }
}
