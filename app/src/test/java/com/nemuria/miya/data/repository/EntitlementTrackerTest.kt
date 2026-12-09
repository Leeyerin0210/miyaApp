package com.nemuria.miya.data.repository

import com.nemuria.miya.domain.model.Entitlement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntitlementTrackerTest {

    private val saved = mutableMapOf<String, Int>()
    private var uid: String? = "chzzk_a"
    private val gates = mutableMapOf<String, CompletableDeferred<Map<String, Any?>>>()
    private var failing = false

    private fun tracker(initial: Entitlement = fallbackEntitlement(uid, null)) = EntitlementTracker(
        initial = initial,
        currentUid = { uid },
        claims = { u, _ ->
            if (failing) error("offline")
            gates[u]?.await() ?: mapOf("subMonth" to 2L)
        },
        cached = { saved[it] },
        remember = { u, m -> saved[u] = m },
    )

    @Test fun `갱신 중 로그아웃하면 로그아웃으로 끝난다`() = runTest(UnconfinedTestDispatcher()) {
        gates["chzzk_a"] = CompletableDeferred()
        val t = tracker()
        val first = launch { t.refresh(false) }
        uid = null
        val second = launch { t.refresh(false) }
        gates.getValue("chzzk_a").complete(mapOf("subMonth" to 5L))
        first.join(); second.join()
        assertEquals(Entitlement(false, null, null), t.state.value)
    }

    @Test fun `앞 유저의 늦은 결과가 새 유저를 덮지 않는다`() = runTest(UnconfinedTestDispatcher()) {
        gates["chzzk_a"] = CompletableDeferred()
        val t = tracker()
        val first = launch { t.refresh(false) }
        uid = "chzzk_b"
        val second = launch { t.refresh(false) }
        gates.getValue("chzzk_a").complete(mapOf("subMonth" to 9L))
        first.join(); second.join()
        assertEquals(Entitlement(true, 2, "b"), t.state.value)
    }

    @Test fun `성공하면 캐시에 저장한다`() = runTest(UnconfinedTestDispatcher()) {
        val t = tracker()
        t.refresh(false)
        assertEquals(2, saved["chzzk_a"])
    }

    @Test fun `실패하면 캐시된 값을 쓴다`() = runTest(UnconfinedTestDispatcher()) {
        saved["chzzk_a"] = 4
        failing = true
        val t = tracker(initial = Entitlement(false, null, null))
        t.refresh(false)
        assertEquals(Entitlement(true, 4, "a"), t.state.value)
    }

    @Test fun `실패하고 캐시도 없으면 미확정이다`() = runTest(UnconfinedTestDispatcher()) {
        failing = true
        val t = tracker(initial = Entitlement(false, null, null))
        t.refresh(false)
        assertEquals(Entitlement(true, null, "a", resolved = false), t.state.value)
    }

    @Test fun `실패하면 이미 있는 값을 유지한다`() = runTest(UnconfinedTestDispatcher()) {
        val t = tracker()
        t.refresh(false)
        failing = true
        t.refresh(true)
        assertEquals(Entitlement(true, 2, "a"), t.state.value)
    }

    @Test fun `초기값은 캐시와 uid로 정해진다`() {
        assertEquals(Entitlement(false, null, null), fallbackEntitlement(null, null))
        assertEquals(Entitlement(false, null, null), fallbackEntitlement("anon", 3))
        assertEquals(Entitlement(true, 3, "a"), fallbackEntitlement("chzzk_a", 3))
        assertEquals(Entitlement(true, null, "a", resolved = false), fallbackEntitlement("chzzk_a", null))
    }
}
