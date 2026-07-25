package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Theme
import com.nemuria.miya.ui.theme.DefaultPrimaryLightHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "이 유저가 읽을 수 있는 테마"를 한 곳에서 계산한다.
 *
 * 보안 규칙이 숨김 테마를 문서째 가리면서 읽기 방식이 두 갈래로 나뉘었다.
 * 무료 테마는 `unlockMethod == "free"` 로 좁힌 목록 쿼리로만 가져올 수 있고,
 * 개방한 숨김 테마는 목록에 절대 안 잡히므로 문서 단위로 관찰해야 한다.
 *
 * 이 계산을 테마·목소리·영상 저장소가 각자 하면 리스너가 세 벌로 늘어나므로
 * 싱글톤 하나로 모으고 [shareIn]으로 공유한다.
 *
 * 개방 목록이 바뀌면 하위 리스너를 통째로 다시 붙이는 것도 중요하다. 규칙이
 * 다른 문서(unlocks)에 기대고 있어서, 이미 떠 있는 리스너는 개방 사실을 스스로
 * 알지 못하고 조건이 어긋나면 PERMISSION_DENIED로 끊긴다.
 */
@Singleton
class AccessibleThemes @Inject constructor(
    private val firestore: FirebaseFirestore,
    firebaseAuth: FirebaseAuth,
    @ApplicationScope private val appScope: CoroutineScope,
) {

    /** 현재 유저가 개방한 테마 id. unlocks 문서 하나가 개방 하나다. */
    val unlockedIds: Flow<Set<String>> =
        unlockedIdsFlow(firebaseAuth.uidFlow()) { uid ->
            firestore.collection("users").document(uid).collection("unlocks")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
                .catch { emit(emptySet()) }
        }.shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val freeThemes: Flow<List<Theme>> =
        firestore.collection("themes")
            .whereEqualTo("unlockMethod", FREE_UNLOCK_METHOD)
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .sortedBy { it.getLong("order") ?: Long.MAX_VALUE } // 갤러리 노출 순서
                    .map { it.toTheme() }
            }
            .catch { emit(emptyList()) }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val unlockedThemeDocs: Flow<List<Theme>> =
        unlockedIds
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(ids.map { themeDoc(it) }) { themes -> themes.filterNotNull() }
                }
            }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** 갤러리에 보여줄 테마 전체: 무료 ∪ 개방한 숨김. */
    val visibleThemes: Flow<List<Theme>> =
        combine(freeThemes, unlockedThemeDocs, unlockedIds, ::mergeThemes)
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * 목소리·영상을 읽을 수 있는 테마 id.
     *
     * 규칙이 소속 테마를 기준으로 판정하므로, 이 집합 밖의 테마로 질의하면
     * 쿼리째 거부된다.
     */
    val accessibleIds: Flow<Set<String>> =
        visibleThemes
            .map { themes -> themes.map { it.id }.toSet() }
            .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * 개방한 숨김 테마 하나를 관찰한다.
     *
     * 개방이 취소되거나 테마가 지워지면 규칙이 막아 예외가 오는데, 그때 전체
     * 스트림이 죽지 않도록 null로 흘려보내고 합칠 때 빠지게 한다.
     */
    private fun themeDoc(themeId: String): Flow<Theme?> =
        firestore.collection("themes").document(themeId)
            .snapshots()
            .map { doc -> if (doc.exists()) doc.toTheme() else null }
            .catch { emit(null) }

    private companion object {
        const val FREE_UNLOCK_METHOD = "free"
    }
}

/** 구 스키마(primary 단일 필드) 문서도 그대로 읽힌다. */
internal fun DocumentSnapshot.toTheme(): Theme = Theme(
    id = id,
    name = getString("name") ?: "미야",
    imageUrl = getString("mainImage"),
    primaryHex = getString("primaryLight") ?: getString("primary") ?: DefaultPrimaryLightHex,
    isDefault = getBoolean("isDefault") ?: false,
    unlockMethod = unlockMethodOf(getString("unlockMethod")),
    isUnlocked = false,
    kind = themeKindOf(getString("kind")),
)
