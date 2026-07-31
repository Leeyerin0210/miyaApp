package com.nemuria.miya.domain.repository

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<FirebaseUser?>
    suspend fun signInWithGoogle(context: Context): Result<FirebaseUser>
    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun sendPasswordResetEmail(email: String): Result<Unit>
    suspend fun signOut()

    /**
     * 계정을 삭제한다.
     *
     * Firebase는 마지막 로그인이 오래되면 삭제를 거부한다. 그때는
     * [Result.failure]로 돌려주고 화면이 다시 로그인하라고 안내한다.
     */
    suspend fun deleteAccount(): Result<Unit>
}
