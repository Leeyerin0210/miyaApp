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

    private val unlockedIdsShared: Flow<Set<String>> by lazy {
        val uid = firebaseAuth.currentUser?.uid
        Log.d(TAG, "unlockedIdsShared 최초 초기화 — 캡처된 uid=$uid")
        if (uid == null) {
            Log.w(TAG, "uid가 null이라 언락 목록이 영구히 빈 값으로 고정됨")
            return@lazy flowOf(emptySet())
        }

        firestore.collection("users").document(uid)
            .snapshots()
            .map { doc ->
                @Suppress("UNCHECKED_CAST")
                val ids = ((doc.get("unlockedThemeIds") as? List<String>) ?: emptyList()).toSet()
                Log.d(
                    TAG,
                    "users/$uid 스냅샷 — exists=${doc.exists()} " +
                        "fromCache=${doc.metadata.isFromCache} unlockedThemeIds=$ids",
                )
                ids
            }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    }

    /** 기본 테마는 항상 개방된 것으로 취급. */
    private fun isUnlocked(theme: Theme, unlockedIds: Set<String>): Boolean =
        theme.isDefault || theme.id in unlockedIds

    override fun getVisibleThemesWithState(): Flow<List<Theme>> =
        allThemesShared.combine(unlockedIdsShared) { themes, unlockedIds ->
            val resolved = themes.map { it.copy(isUnlocked = isUnlocked(it, unlockedIds)) }
            Log.d(
                TAG,
                "갤러리 재계산 — unlockedIds=$unlockedIds " +
                    "상태=${resolved.map { "${it.id}:unlocked=${it.isUnlocked}:${it.unlockMethod}" }}",
            )
            resolved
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

    override suspend fun unlockTheme(themeId: String) {
        val uid = firebaseAuth.currentUser?.uid
        Log.d(TAG, "unlockTheme 호출 — themeId=$themeId, 현재 uid=$uid")
        if (uid == null) {
            Log.w(TAG, "로그인 상태가 아니라 언락 쓰기를 건너뜀")
            return
        }
        try {
            firestore.collection("users").document(uid).set(
                hashMapOf("unlockedThemeIds" to FieldValue.arrayUnion(themeId)),
                SetOptions.merge(),
            ).await()
            Log.d(TAG, "언락 쓰기 성공 — users/$uid += $themeId")
        } catch (e: Exception) {
            Log.e(TAG, "언락 쓰기 실패 — users/$uid += $themeId", e)
            // 상위(ViewModel)에서 재시도/알림 처리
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
        const val TAG = "MiyaThemeDebug"
    }
}
