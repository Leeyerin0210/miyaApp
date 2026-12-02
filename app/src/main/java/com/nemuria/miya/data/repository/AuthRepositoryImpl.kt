package com.nemuria.miya.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.nemuria.miya.domain.repository.AuthRepository
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
) : AuthRepository {

    override suspend fun ensureSignedIn(): Result<Unit> {
        // 저장된 세션이 있으면 네트워크를 타지 않는다. 두 번째 실행부터는 여기서 끝난다.
        if (firebaseAuth.currentUser != null) return Result.success(Unit)
        return runCatching {
            firebaseAuth.signInAnonymously().await()
            Unit
        }.recoverCatching { cause ->
            // 화면에는 "연결하지 못했어요"만 보여 준다. 유저가 할 수 있는 일이
            // 다시 시도뿐이라서다. 하지만 **원인을 삼키면 안 된다** — 가장 흔한
            // 실패는 네트워크가 아니라 Firebase 콘솔에서 익명 인증 공급자가 꺼져
            // 있는 것(OPERATION_NOT_ALLOWED / ADMIN_RESTRICTED_OPERATION)이고,
            // 그 둘은 화면에서 똑같이 보인다. 로그와 cause로 구분할 수 있게 둔다.
            Log.w(TAG, "익명 로그인 실패. 콘솔에서 익명 인증이 켜져 있는지 확인할 것", cause)
            throw IllegalStateException(SIGN_IN_FAILED, cause)
        }
    }

    private companion object {
        const val TAG = "MiyaAuth"
        const val SIGN_IN_FAILED =
            "서버에 연결하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요."
    }
}
