package com.nemuria.miya.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.ThemeUnlockMethod
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import com.nemuria.miya.ui.theme.DefaultPrimaryLightHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ThemeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    @ApplicationScope private val appScope: CoroutineScope,
) : ThemeRepository {

    private val allThemesShared = firestore.collection("themes")
        .snapshots()
        .map { snapshot ->
            snapshot.documents
                .sortedBy { doc -> doc.getLong("order") ?: Long.MAX_VALUE } // 갤러리 노출 순서
                .map { doc ->
                    Theme(
                        id = doc.id,
                        name = doc.getString("name") ?: "미야",
                        imageUrl = doc.getString("mainImage"),
                        // 구 스키마(primary 단일 필드) 문서도 그대로 읽힌다.
                        primaryHex = doc.getString("primaryLight")
                            ?: doc.getString("primary")
                            ?: DefaultPrimaryLightHex,
                        isDefault = doc.getBoolean("isDefault") ?: false,
                        unlockMethod = if (doc.getString("unlockMethod") == "code") {
                            ThemeUnlockMethod.CODE
                        } else {
                            ThemeUnlockMethod.FREE
                        },
                        isUnlocked = false,
                    )
                }
        }
        .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val unlockedIdsShared: Flow<Set<String>> =
        unlockedIdsFlow(firebaseAuth.uidFlow()) { uid ->
            firestore.collection("users").document(uid)
                .snapshots()
                .map { doc ->
                    @Suppress("UNCHECKED_CAST")
                    ((doc.get("unlockedThemeIds") as? List<String>) ?: emptyList()).toSet()
                }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** 기본 테마는 항상 개방된 것으로 취급. */
    private fun isUnlocked(theme: Theme, unlockedIds: Set<String>): Boolean =
        theme.isDefault || theme.id in unlockedIds

    override fun getVisibleThemesWithState(): Flow<List<Theme>> =
        allThemesShared.combine(unlockedIdsShared) { themes, unlockedIds ->
            themes
                .map { it.copy(isUnlocked = isUnlocked(it, unlockedIds)) }
                // code 테마는 개방 전엔 숨김
                .filter { it.unlockMethod == ThemeUnlockMethod.FREE || it.isUnlocked }
        }

    override fun getUnlockedThemes(): Flow<List<Theme>> =
        allThemesShared.combine(unlockedIdsShared) { themes, unlockedIds ->
            themes
                .filter { isUnlocked(it, unlockedIds) }
                .map { it.copy(isUnlocked = true) }
        }

    override fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>> =
        firestore.collection("voices")
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .filter { it.getString("themeId") == themeId }
                    .map { doc ->
                        VoiceAsset(
                            id = doc.id,
                            themeId = doc.getString("themeId") ?: "",
                            name = doc.getString("name") ?: "",
                            audioUrl = doc.getString("audioUrl") ?: "",
                        )
                    }
            }

    override suspend fun unlockTheme(themeId: String): Result<Unit> {
        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
        return try {
            firestore.collection("users").document(uid).set(
                hashMapOf("unlockedThemeIds" to FieldValue.arrayUnion(themeId)),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            // 예전에는 여기서 조용히 삼켜서, 개방이 실패해도 화면이 아무 반응 없이
            // 그대로 있었다. 원인 추적도 불가능했다. 이제는 위로 올려 보여준다.
            Log.e(TAG, "언락 쓰기 실패 — users/$uid += $themeId", e)
            Result.failure(e)
        }
    }

    override suspend fun redeemCode(code: String): Result<Theme> {
        val uid = firebaseAuth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("로그인이 필요합니다."))
        return try {
            val codeDoc = firestore.collection("codes").document(code.trim()).get().await()
            val active = codeDoc.getBoolean("active") ?: false
            val themeId = codeDoc.getString("themeId")
            if (!codeDoc.exists() || !active || themeId.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("유효하지 않은 코드입니다."))
            }
            firestore.collection("users").document(uid).set(
                hashMapOf("unlockedThemeIds" to FieldValue.arrayUnion(themeId)),
                SetOptions.merge(),
            ).await()

            val themeDoc = firestore.collection("themes").document(themeId).get().await()
            Result.success(
                Theme(
                    id = themeId,
                    name = themeDoc.getString("name") ?: "미야",
                    imageUrl = themeDoc.getString("mainImage"),
                    primaryHex = themeDoc.getString("primaryLight")
                        ?: themeDoc.getString("primary")
                        ?: DefaultPrimaryLightHex,
                    isDefault = themeDoc.getBoolean("isDefault") ?: false,
                    unlockMethod = ThemeUnlockMethod.CODE,
                    isUnlocked = true,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "ThemeRepository"
    }
}
