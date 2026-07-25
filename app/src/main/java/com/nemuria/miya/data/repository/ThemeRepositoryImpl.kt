package com.nemuria.miya.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeUnlockMethod
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.DefaultPrimaryLightHex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ThemeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val functions: FirebaseFunctions,
    private val accessibleThemes: AccessibleThemes,
) : ThemeRepository {

    // 클라이언트 필터링은 더 이상 없다. 숨김 테마는 서버가 아예 보내지 않는다.
    override fun getVisibleThemesWithState(): Flow<List<Theme>> = accessibleThemes.visibleThemes

    override fun getUnlockedThemes(): Flow<List<Theme>> =
        accessibleThemes.visibleThemes.map { themes -> themes.filter { it.isUnlocked } }

    override fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>> =
        firestore.collection("voices")
            .whereEqualTo("themeId", themeId)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.map { doc ->
                    VoiceAsset(
                        id = doc.id,
                        themeId = doc.getString("themeId") ?: "",
                        name = doc.getString("name") ?: "",
                        audioUrl = doc.getString("audioUrl") ?: "",
                    )
                }
            }
            // 개방이 풀리면 규칙이 막는다. 목록이 비는 것이 맞는 동작이다.
            .catch { emit(emptyList()) }

    /**
     * 무료 테마 "받기".
     *
     * 규칙이 unlockMethod가 free인 테마에 대해서만 이 문서 생성을 허용한다.
     * 코드 전용 테마는 이 경로로 열 수 없다.
     */
    override suspend fun unlockTheme(themeId: String): Result<Unit> {
        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
        val ref = firestore.collection("users").document(uid)
            .collection("unlocks").document(themeId)
        return try {
            ref.set(mapOf("via" to "free", "unlockedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: Exception) {
            // 규칙은 create만 허용한다. 이미 개방된 테마를 다시 받으면 update로
            // 취급돼 거부되는데, 그건 실패가 아니라 이미 목적이 이뤄진 상태다.
            val alreadyUnlocked = runCatching { ref.get().await().exists() }.getOrDefault(false)
            if (alreadyUnlocked) {
                Result.success(Unit)
            } else {
                Log.e(TAG, "무료 개방 실패 — users/$uid/unlocks/$themeId", e)
                Result.failure(e)
            }
        }
    }

    /**
     * 코드 개방.
     *
     * 클라이언트는 codes 컬렉션을 읽을 수 없다. 검증도 개방도 서버 함수만 한다.
     * 성공 응답에 테마 정보가 실려 오는데, 리스너 재구독이 끝나기 전에 성공
     * 화면을 띄워야 해서다.
     */
    override suspend fun redeemCode(code: String): Result<Theme> {
        firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
        return try {
            val response = functions
                .getHttpsCallable("redeemCode")
                .call(mapOf("code" to code.trim()))
                .await()
            val data = response.getData() as? Map<*, *>
                ?: return Result.failure(IllegalStateException(CONNECTION_FAILED))
            val themeId = data["themeId"] as? String
            if (themeId.isNullOrBlank()) {
                return Result.failure(IllegalStateException(CONNECTION_FAILED))
            }
            Result.success(
                Theme(
                    id = themeId,
                    name = data["name"] as? String ?: "미야",
                    imageUrl = data["imageUrl"] as? String,
                    primaryHex = data["primaryHex"] as? String ?: DefaultPrimaryLightHex,
                    isDefault = false,
                    unlockMethod = ThemeUnlockMethod.CODE,
                    isUnlocked = true,
                    kind = themeKindOf(data["kind"] as? String),
                ),
            )
        } catch (e: FirebaseFunctionsException) {
            Result.failure(IllegalArgumentException(messageFor(e), e))
        } catch (e: Exception) {
            // 콜드스타트 타임아웃·네트워크 단절. 코드가 틀린 것과 구분해서 알린다.
            Log.e(TAG, "코드 개방 호출 실패", e)
            Result.failure(IllegalStateException(CONNECTION_FAILED, e))
        }
    }

    private fun messageFor(e: FirebaseFunctionsException): String = when (e.code) {
        FirebaseFunctionsException.Code.INVALID_ARGUMENT ->
            e.message ?: "유효하지 않은 코드입니다."
        FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ->
            e.message ?: "시도가 너무 많습니다. 잠시 후 다시 시도해 주세요."
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> "로그인이 필요합니다."
        else -> CONNECTION_FAILED
    }

    private companion object {
        const val TAG = "ThemeRepository"
        const val CONNECTION_FAILED = "지금 연결이 어렵습니다. 잠시 후 다시 시도해 주세요."
    }
}
