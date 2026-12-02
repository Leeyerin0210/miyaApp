package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.domain.repository.ThemeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ThemeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val session: FirebaseSession,
    private val accessibleThemes: AccessibleThemes,
) : ThemeRepository {

    override fun getVisibleThemes(): Flow<List<Theme>> = accessibleThemes.visibleThemes

    override fun getThemeVoices(themeId: String): Flow<List<VoiceAsset>> =
        session.after {
            firestore.collection("voices")
                .whereEqualTo("themeId", themeId)
                .snapshots()
        }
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
            // 세션이 없거나 연결이 끊기면 규칙이 막는다. 목록이 비는 것이 맞는 동작이다.
            .catch { emit(emptyList()) }
}
