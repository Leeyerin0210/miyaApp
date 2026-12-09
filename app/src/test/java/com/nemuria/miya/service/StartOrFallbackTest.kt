package com.nemuria.miya.service

import org.junit.Assert.assertEquals
import org.junit.Test

class StartOrFallbackTest {
    @Test fun `시작이 성공하면 대체 경로를 타지 않는다`() {
        val calls = mutableListOf<String>()
        startOrFallback(start = { calls += "start" }, fallback = { calls += "fallback" })
        assertEquals(listOf("start"), calls)
    }

    @Test fun `시작이 예외를 던지면 대체 경로를 탄다`() {
        val calls = mutableListOf<String>()
        startOrFallback(
            start = { throw IllegalStateException("blocked") },
            fallback = { calls += "fallback" },
            onError = {},
        )
        assertEquals(listOf("fallback"), calls)
    }
}
