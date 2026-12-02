package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firestore를 읽기 전에 세션이 생길 때까지 기다리는 문.
 *
 * 보안 규칙이 테마·목소리·영상 읽기에 `request.auth`를 요구한다. 첫 실행에는 화면이
 * 세션 게이트 밑에서 먼저 그려지면서 리스너를 열고, 익명 로그인은 그보다 1초쯤 늦게
 * 끝난다. 세션 없이 연 리스너는 PERMISSION_DENIED로 닫히고 **다시 열리지 않는다** —
 * 그래서 첫 실행 내내 갤러리가 비어 있었다(2026-12-02 에뮬레이터에서 확인).
 *
 * 세션을 만드는 쪽은 [com.nemuria.miya.domain.repository.AuthRepository]이고,
 * 여기는 기다리기만 한다. 두 번째 실행부터는 저장된 세션이 있어 바로 지나간다.
 */
@Singleton
class FirebaseSession @Inject constructor(
    private val auth: FirebaseAuth,
) {
    val isActive: Boolean get() = auth.currentUser != null

    /** 세션이 생길 때까지 멈춘다. 이미 있으면 바로 돌아온다. */
    suspend fun await() {
        if (isActive) return
        callbackFlow {
            val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser != null) }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }.first { it }
    }

    /** 세션이 생긴 뒤에야 [open]이 만드는 흐름을 연다. */
    fun <T> after(open: () -> Flow<T>): Flow<T> = flow {
        await()
        emitAll(open())
    }
}
