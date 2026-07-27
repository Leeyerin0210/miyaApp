package com.nemuria.miya.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.domain.model.DDay
import com.nemuria.miya.domain.repository.DDayRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class DDayRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
) : DDayRepository {
    override fun getDDays(): Flow<List<DDay>> =
        firestore.collection("ddays")
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE }
                    .mapNotNull { doc ->
                        val dateStr = doc.getString("date") ?: return@mapNotNull null
                        DDay(
                            id = doc.id,
                            emoji = doc.getString("emoji") ?: "",
                            title = doc.getString("title") ?: "",
                            date = LocalDate.parse(dateStr),
                            repeatsYearly = doc.getBoolean("repeatsYearly") ?: false,
                            // 필드가 없으면 null이고, 그게 곧 회차를 세지 않는다는 뜻이다.
                            baseYear = doc.getLong("baseYear")?.toInt(),
                            imageUrl = doc.getString("mainImage"),
                            order = (doc.getLong("order") ?: 0L).toInt(),
                        )
                    }
            }
}
