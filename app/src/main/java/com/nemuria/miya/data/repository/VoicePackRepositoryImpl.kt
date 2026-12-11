package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.VoicePack
import com.nemuria.miya.domain.repository.VoicePackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject

/**
 * `voicePacks` 컬렉션을 읽는다.
 *
 * 갤러리와 알람 화면이 같은 목록을 보므로 리스너 한 벌을 [shareIn]으로 나눠 쓴다.
 * `draft`의 뜻과 한계는 테마와 같다 — [AccessibleThemes] 참고.
 */
class VoicePackRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val session: FirebaseSession,
    @ApplicationScope private val appScope: CoroutineScope,
) : VoicePackRepository {

    private val visiblePacks: Flow<List<VoicePack>> =
        session.after { firestore.collection("voicePacks").snapshots() }
            .map { snapshot ->
                snapshot.documents
                    .filterNot { it.getBoolean("draft") == true }
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE }
                    .map {
                        VoicePack(
                            id = it.id,
                            name = it.getString("name") ?: "",
                            minSubMonth = it.minSubMonthOf(),
                            themeIds = (it.get("themeIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        )
                    }
            }
            // 세션이 없거나 연결이 끊기면 규칙이 막는다. 목록이 비는 것이 맞는 동작이다.
            .catch { emit(emptyList()) }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    override fun getVisiblePacks(): Flow<List<VoicePack>> = visiblePacks
}
