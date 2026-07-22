package com.nemuria.miya.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UnlockedThemeIdsTest {

    private val perUser = mapOf(
        "userA" to setOf("themeA"),
        "userB" to setOf("themeB"),
    )

    @Test
    fun `로그인한 uid의 개방 목록을 흘려보낸다`() = runTest {
        val uids = MutableStateFlow<String?>("userA")
        val seen = mutableListOf<Set<String>>()

        val job = launch { unlockedIdsFlow(uids) { flowOf(perUser.getValue(it)) }.toList(seen) }
        runCurrent()
        job.cancel()

        assertEquals(listOf(setOf("themeA")), seen)
    }

    @Test
    fun `계정이 바뀌면 새 uid의 목록으로 갈아탄다`() = runTest {
        val uids = MutableStateFlow<String?>("userA")
        val seen = mutableListOf<Set<String>>()

        val job = launch { unlockedIdsFlow(uids) { flowOf(perUser.getValue(it)) }.toList(seen) }
        runCurrent()
        uids.value = "userB"
        runCurrent()
        job.cancel()

        assertEquals(listOf(setOf("themeA"), setOf("themeB")), seen)
    }

    @Test
    fun `로그아웃하면 빈 집합이 된다`() = runTest {
        val uids = MutableStateFlow<String?>("userA")
        val seen = mutableListOf<Set<String>>()

        val job = launch { unlockedIdsFlow(uids) { flowOf(perUser.getValue(it)) }.toList(seen) }
        runCurrent()
        uids.value = null
        runCurrent()
        job.cancel()

        assertEquals(listOf(setOf("themeA"), emptySet<String>()), seen)
    }

    @Test
    fun `로그아웃 후 다시 로그인하면 목록이 복구된다`() = runTest {
        val uids = MutableStateFlow<String?>(null)
        val seen = mutableListOf<Set<String>>()

        val job = launch { unlockedIdsFlow(uids) { flowOf(perUser.getValue(it)) }.toList(seen) }
        runCurrent()
        uids.value = "userA"
        runCurrent()
        job.cancel()

        // 로그아웃 상태로 시작해도 로그인 시점에 uid를 다시 읽어야 한다.
        assertEquals(listOf(emptySet<String>(), setOf("themeA")), seen)
    }

    @Test
    fun `같은 uid가 다시 방출돼도 재구독하지 않는다`() = runTest {
        val uids = MutableStateFlow<String?>("userA")
        var subscriptions = 0
        val seen = mutableListOf<Set<String>>()

        val job = launch {
            unlockedIdsFlow(uids) { uid ->
                subscriptions++
                flowOf(perUser.getValue(uid))
            }.toList(seen)
        }
        runCurrent()
        uids.value = "userA"
        runCurrent()
        job.cancel()

        assertEquals(1, subscriptions)
        assertEquals(listOf(setOf("themeA")), seen)
    }
}
