package com.nemuria.miya.util

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * Storage로 나가는 이미지 요청에 로그인 토큰을 붙이고, 다운로드 토큰은 떼어 낸다.
 *
 * 예전에는 어드민이 `getDownloadURL()`로 받은 URL을 Firestore에 저장했고 앱은
 * 그 URL을 그대로 열었다. 그 URL에 붙은 `?token=`은 **보안 규칙을 통째로
 * 우회한다** — 토큰 자체가 접근 권한이라서다. 그래서 URL 한 줄만 새어 나가면
 * 숨김 테마의 파일이 인터넷 전체에 열렸다.
 *
 * 여기서 두 가지를 한다:
 * 1. `token` 쿼리 파라미터를 지운다. 남겨 두면 규칙이 있으나 마나다.
 * 2. `Authorization: Firebase <idToken>`을 붙인다. 이래야 storage.rules가
 *    `request.auth`를 보고 판정할 수 있다.
 *
 * 목소리·영상은 Storage SDK가 인증을 알아서 붙이므로 이 인터셉터를 타지 않는다.
 * 이미지는 Coil이 직접 HTTP로 받아 오기 때문에 여기가 필요하다.
 */
class FirebaseStorageAuthInterceptor(
    private val auth: FirebaseAuth,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != STORAGE_HOST) return chain.proceed(request)

        val strippedUrl = request.url.newBuilder()
            .removeAllQueryParameters(DOWNLOAD_TOKEN_PARAM)
            .build()

        val builder = request.newBuilder().url(strippedUrl)
        // 로그아웃 상태면 헤더 없이 보낸다. 규칙이 거부할 테고, 그게 맞다.
        currentIdToken()?.let { builder.header("Authorization", "Firebase $it") }

        return chain.proceed(builder.build())
    }

    /**
     * 유효한 토큰이 캐시돼 있으면 즉시 돌아온다. 만료됐을 때만 네트워크를 탄다.
     * OkHttp의 백그라운드 스레드에서 불리므로 블로킹해도 된다.
     */
    private fun currentIdToken(): String? {
        val user = auth.currentUser ?: return null
        return runCatching {
            Tasks.await(user.getIdToken(false), TOKEN_TIMEOUT_SECONDS, TimeUnit.SECONDS).token
        }.getOrNull()
    }

    private companion object {
        const val STORAGE_HOST = "firebasestorage.googleapis.com"
        const val DOWNLOAD_TOKEN_PARAM = "token"
        const val TOKEN_TIMEOUT_SECONDS = 10L
    }
}
