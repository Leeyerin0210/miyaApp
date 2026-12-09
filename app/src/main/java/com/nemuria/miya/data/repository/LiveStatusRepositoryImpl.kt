package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.nemuria.miya.domain.model.LiveSnapshot
import com.nemuria.miya.domain.repository.LiveStatusRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import javax.inject.Inject

/** 서버가 쓰는 `liveStatus/miya` 문서를 스냅샷 리스너로 읽는다. 세션이 생긴 뒤에 연다. */
class LiveStatusRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val session: FirebaseSession,
) : LiveStatusRepository {

    override fun observe(): Flow<LiveSnapshot?> = session.after {
        callbackFlow {
            val registration = firestore.collection("liveStatus").document("miya")
                .addSnapshotListener { doc, error ->
                    if (error != null) {
                        trySend(null)
                        return@addSnapshotListener
                    }
                    val status = doc?.getString("status")
                    val checkedAt = doc?.getTimestamp("checkedAt")
                    trySend(
                        if (status == null || checkedAt == null) null
                        else LiveSnapshot(status, checkedAt.toDate().time),
                    )
                }
            awaitClose { registration.remove() }
        }
    }.catch { emit(null) }
}
