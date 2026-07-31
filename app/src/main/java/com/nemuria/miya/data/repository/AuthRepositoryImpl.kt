package com.nemuria.miya.data.repository

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.nemuria.miya.domain.repository.AuthRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val credentialManager: CredentialManager,
    private val firestore: FirebaseFirestore,
    private val functions: com.google.firebase.functions.FirebaseFunctions,
) : AuthRepository {

    override val currentUser: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    override suspend fun signInWithGoogle(context: Context): Result<FirebaseUser> {
        return try {
            val rawNonce = UUID.randomUUID().toString()
            val bytes = rawNonce.toByteArray()
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(bytes)
            val hashedNonce = digest.fold("") { str, it -> str + "%02x".format(it) }

            // Strings.xml에서 Web Client ID를 가져옵니다 (google-services.json 에서 자동 생성되거나 수동 입력)
            val webClientId = context.getString(com.nemuria.miya.R.string.google_web_client_id)

            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setNonce(hashedNonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context = context, request = request)
            val credential = result.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(authCredential).await()
                
                authResult.user?.let { user ->
                    try {
                        val userData = hashMapOf(
                            "displayName" to (user.displayName ?: "User"),
                            "email" to (user.email ?: ""),
                            "photoUrl" to (user.photoUrl?.toString() ?: "")
                        )
                        firestore.collection("users").document(user.uid)
                            .set(userData, SetOptions.merge())
                            .await()
                    } catch (e: Exception) {
                        // DB 저장에 예기치 않게 실패해도 로그인 세션 자체는 성공한 것으로 간주합니다.
                    }
                    Result.success(user)
                } ?: Result.failure(Exception("Firebase Sign-In failed: Null user"))
            } else {
                Result.failure(Exception("Unexpected credential type: \${credential.type}"))
            }
        } catch (e: androidx.credentials.exceptions.NoCredentialException) {
            // 기기에 구글 계정이 없거나 전부 걸러진 경우다. 원인을 모르는 실패로
            // 보이면 유저가 버튼만 계속 누른다. 이메일 로그인 쪽으로 안내한다.
            Result.failure(
                IllegalStateException("이 기기에 사용할 수 있는 구글 계정이 없어요. 이메일로 로그인해 주세요."),
            )
        } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
            // 유저가 스스로 창을 닫았다. 오류 문구를 띄울 일이 아니다.
            Result.failure(IllegalStateException(""))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val authResult = firebaseAuth.signInWithEmailAndPassword(email, password).await()
            authResult.user?.let { Result.success(it) }
                ?: Result.failure(Exception("Firebase Sign-In failed: Null user"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser> {
        return try {
            val authResult = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
            val user = authResult.user
                ?: return Result.failure(Exception("Firebase Sign-Up failed: Null user"))
            try {
                val userData = hashMapOf(
                    "displayName" to (user.displayName ?: "User"),
                    "email" to (user.email ?: ""),
                    "photoUrl" to (user.photoUrl?.toString() ?: ""),
                )
                firestore.collection("users").document(user.uid)
                    .set(userData, SetOptions.merge())
                    .await()
            } catch (e: Exception) {
                // DB 저장에 예기치 않게 실패해도 계정 생성 자체는 성공한 것으로 간주합니다.
            }
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            firebaseAuth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signOut() {
        firebaseAuth.signOut()
    }

    /**
     * 서버에 삭제를 맡긴다.
     *
     * 클라이언트에서 지우면 `users/{uid}/unlocks` 하위 컬렉션이 남고(재귀 삭제가
     * 없다), 마지막 로그인이 오래된 유저는 다시 로그인하라는 벽에 부딪힌다.
     * 함수 쪽은 admin 권한이라 둘 다 없다.
     */
    override suspend fun deleteAccount(): Result<Unit> {
        firebaseAuth.currentUser
            ?: return Result.failure(IllegalStateException("로그인 상태가 아닙니다."))
        return try {
            functions.getHttpsCallable("deleteAccount").call().await()
            // 계정이 사라졌으니 기기에 남은 세션도 정리한다. 이걸 빼면 앱이 로그인
            // 상태로 보이면서 모든 요청이 실패한다.
            firebaseAuth.signOut()
            Result.success(Unit)
        } catch (e: com.google.firebase.functions.FirebaseFunctionsException) {
            // 함수가 주는 message는 "NOT_FOUND" 같은 코드 이름이다. 그대로 띄우면
            // 유저는 무슨 일이 일어났는지 알 수 없다.
            Result.failure(IllegalStateException(DELETE_FAILED))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(DELETE_FAILED))
        }
    }

    private companion object {
        const val DELETE_FAILED = "계정을 삭제하지 못했습니다. 인터넷 연결을 확인하고 다시 시도해 주세요."
    }
}
