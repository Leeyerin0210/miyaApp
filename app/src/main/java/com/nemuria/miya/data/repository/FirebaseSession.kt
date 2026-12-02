package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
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

    /**
     * Storage 파일을 HTTP로 직접 열 때 붙일 헤더.
     *
     * 관리자 웹은 다운로드 토큰 없는 URL을 저장한다(토큰이 박힌 URL은 보안 규칙을
     * 우회해서다). 그래서 URL만 넘기면 Storage가 403으로 거절한다. 이미지는 Coil의
     * [com.nemuria.miya.util.FirebaseStorageAuthInterceptor]가, 다운로드는
     * Storage SDK가 토큰을 붙이지만, MediaPlayer로 바로 여는 미리듣기는 둘 다
     * 타지 않는다 — 그래서 미리듣기만 소리가 나지 않았다(2026-12-02).
     *
     * 세션이 없으면 빈 맵을 돌려준다. 규칙이 거부할 테고, 그게 맞다.
     *
     * **Storage 호스트일 때만 붙인다.** URL은 Firestore 문서에서 오므로, 관리자 실수나
     * 잘못된 데이터로 다른 주소가 들어오면 그쪽에 로그인 토큰을 넘기게 된다.
     * 이미지 인터셉터와 같은 기준이다. 그리고 https만 받는다.
     */
    suspend fun storageHeaders(url: String): Map<String, String> {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return emptyMap()
        if (uri.scheme != "https" || uri.host != STORAGE_HOST) return emptyMap()
        val token = runCatching {
            auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull() ?: return emptyMap()
        return mapOf("Authorization" to "Firebase $token")
    }

    private companion object {
        const val STORAGE_HOST = "firebasestorage.googleapis.com"
    }

    /** 세션이 생긴 뒤에야 [open]이 만드는 흐름을 연다. */
    fun <T> after(open: () -> Flow<T>): Flow<T> = flow {
        await()
        emitAll(open())
    }
}
