package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.domain.model.Notice
import com.nemuria.miya.domain.model.sortNotices
import com.nemuria.miya.domain.repository.NoticeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * 공지를 Firestore에서 그대로 읽는다.
 *
 * Room 캐시를 두지 않는다 — ddays·schedules와 같은 성격이고, 앱이 켜져 있는
 * 동안 스냅샷이 알아서 최신을 물어 온다.
 */
class NoticeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
) : NoticeRepository {

    override fun getNotices(): Flow<List<Notice>> =
        firestore.collection("notices")
            .snapshots()
            .map { snapshot ->
                sortNotices(
                    snapshot.documents.mapNotNull { doc ->
                        // 시각이 없으면 정렬할 수 없다. 어드민을 거치지 않고
                        // 만들어진 문서이므로 목록에서 버린다.
                        val createdAt = doc.getTimestamp("createdAt") ?: return@mapNotNull null
                        Notice(
                            id = doc.id,
                            title = doc.getString("title") ?: "",
                            body = doc.getString("body") ?: "",
                            createdAt = createdAt.toInstant(),
                            pinned = doc.getBoolean("pinned") ?: false,
                            imageUrl = doc.getString("mainImage")?.takeIf { it.isNotBlank() },
                        )
                    },
                )
            }
            .catch { emit(emptyList()) }
}
