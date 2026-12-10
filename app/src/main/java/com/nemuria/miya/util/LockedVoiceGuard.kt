package com.nemuria.miya.util

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.nemuria.miya.data.repository.EntitlementRepository
import com.nemuria.miya.data.repository.minSubMonthOf
import com.nemuria.miya.data.repository.packIdOf
import com.nemuria.miya.domain.model.Entitlement
import com.nemuria.miya.domain.model.SubscriberLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 알람이 울릴 때 이 목소리·영상을 재생해도 되는지. 구독이 끝나 잠긴 팩이면 false다.
 *
 * 알람이 안 울리는 것이 무엇보다 나쁘다. 그래서 모르면 언제나 재생한다(true):
 * 팩 정보를 못 찾거나, 오류가 나거나, [LOOKUP_TIMEOUT_MS] 안에 답이 없을 때 모두.
 * 팩 정보는 Firestore **기기 캐시만** 읽는다 — 알람은 네트워크를 기다리지 않는다.
 * 목록 화면이 `voices`·`videos`·`voicePacks`를 통째로 듣고 있어 캐시가 채워진다.
 *
 * 구독 상태는 [EntitlementRepository.entitlement]의 지금 값을 쓴다. 처음 값이 기기에
 * 저장된 uid별 캐시에서 바로 나오므로, 알람으로 막 깨어난 프로세스에서도 쓸 수 있다.
 * 그래서 울릴 때의 판정은 **캐시된 구독 상태**를 따른다. 앱이 낮아진 클레임을 받기 전까지는
 * 옛 `subMonth`로 잠긴 목소리가 그대로 울릴 수 있다. 일부러 그렇게 둔다 — 알람은 네트워크를
 * 기다리지 않는다. 새로 받는 파일은 Storage 규칙이 진짜로 막는다.
 */
@Singleton
class LockedVoiceGuard @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val entitlementRepository: EntitlementRepository,
) {
    suspend fun isPlayable(voiceId: String): Boolean = isAssetPlayable("voices", voiceId)

    suspend fun isVideoPlayable(videoId: String): Boolean = isAssetPlayable("videos", videoId)

    private suspend fun isAssetPlayable(collection: String, assetId: String): Boolean {
        if (assetId.isBlank()) return true
        return playableWithin(LOOKUP_TIMEOUT_MS, entitlementRepository.entitlement.value) {
            packMinSubMonth(collection, assetId)
        }
    }

    /** 목소리·영상 문서 → 팩 문서 순으로 캐시에서만 읽는다. 어느 쪽이든 없으면 null. */
    private suspend fun packMinSubMonth(collection: String, assetId: String): Int? {
        val asset = firestore.collection(collection).document(assetId).get(Source.CACHE).await()
        if (!asset.exists()) return null
        val packId = packIdOf(asset).takeIf { it.isNotBlank() } ?: return null
        val pack = firestore.collection("voicePacks").document(packId).get(Source.CACHE).await()
        return if (pack.exists()) pack.minSubMonthOf() else null
    }

    companion object {
        /** 팩을 찾는 데 쓸 수 있는 최대 시간. 이보다 늦으면 원래 소리로 울린다. */
        const val LOOKUP_TIMEOUT_MS = 1_000L
    }
}

/** 팩의 개방 개월수를 모르면([packMinSubMonth]가 null) 재생한다. 그 밖에는 잠금 판정을 따른다. */
fun playableDecision(packMinSubMonth: Int?, entitlement: Entitlement): Boolean =
    packMinSubMonth == null || SubscriberLock.isUnlocked(packMinSubMonth, entitlement)

/**
 * [lookup]으로 팩의 개방 개월수를 찾아 판정한다. [timeoutMs] 안에 답이 없거나 예외가 나면 재생한다.
 * 구독 상태를 아직 모르면 어차피 재생이므로 찾지도 않는다.
 */
internal suspend fun playableWithin(
    timeoutMs: Long,
    entitlement: Entitlement,
    lookup: suspend () -> Int?,
): Boolean {
    if (!entitlement.resolved) return true
    val min = try {
        withTimeoutOrNull(timeoutMs) { lookup() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null // 캐시에 없으면 Firestore가 예외를 낸다. 모르는 것이니 재생한다.
    }
    return playableDecision(min, entitlement)
}
