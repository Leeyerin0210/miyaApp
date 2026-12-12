package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 로그인 세션이 있으면 Storage 요청에 그 토큰을 붙여 주는 곳.
 *
 * 로그인하지 않은 이용자에게는 세션을 만들지 않는다(2026-12-12). 잠기지 않은 콘텐츠는
 * 보안 규칙이 누구에게나 열어 두므로 세션이 없어도 읽힌다. 세션이 쓰이는 곳은
 * 치지직으로 로그인한 팬이 구독자 전용 파일을 열 때뿐이다 — 규칙이 토큰의
 * `subMonth` 클레임을 보고 연다.
 */
@Singleton
class FirebaseSession @Inject constructor(
    private val auth: FirebaseAuth,
) {
    /**
     * Storage 파일을 HTTP로 직접 열 때 붙일 헤더.
     *
     * 관리자 웹은 다운로드 토큰 없는 URL을 저장한다(토큰이 박힌 URL은 보안 규칙을
     * 우회해서다). 그래서 구독자 전용 파일은 URL만 넘기면 Storage가 403으로 거절한다. 이미지는 Coil의
     * [com.nemuria.miya.util.FirebaseStorageAuthInterceptor]가, 다운로드는
     * Storage SDK가 토큰을 붙이지만, MediaPlayer로 바로 여는 미리듣기는 둘 다
     * 타지 않는다 — 그래서 미리듣기만 소리가 나지 않았다(2026-12-02).
     *
     * 세션이 없으면 빈 맵을 돌려준다. 잠기지 않은 파일은 그대로 열리고, 잠긴 파일은
     * 규칙이 거부한다. 그게 맞다.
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
}
