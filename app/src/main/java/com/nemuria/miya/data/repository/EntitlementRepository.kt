package com.nemuria.miya.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Entitlement
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

private const val CHZZK_UID_PREFIX = "chzzk_"

private val Anonymous = Entitlement(false, null, null)

/**
 * Auth 토큰의 클레임을 [Entitlement]로 바꾼다.
 *
 * 치지직 유저(uid `chzzk_{channelId}`)만 로그인으로 친다. `subMonth` 클레임이 아직 없으면
 * 로그인은 했지만 구독하지 않은 것(0개월)이다. 클레임 숫자는 Long·Double 어느 쪽으로
 * 풀려도 읽는다.
 */
internal fun entitlementOf(uid: String?, claims: Map<String, Any?>): Entitlement {
    if (uid == null || !uid.startsWith(CHZZK_UID_PREFIX)) return Anonymous
    val subMonth = (claims["subMonth"] as? Number)?.toInt() ?: 0
    return Entitlement(true, subMonth, uid.removePrefix(CHZZK_UID_PREFIX))
}

/** 클레임을 읽지 못할 때의 값. 캐시가 있으면 그것을, 치지직 유저인데 캐시도 없으면 미확정이다. */
internal fun fallbackEntitlement(uid: String?, cachedSubMonth: Int?): Entitlement {
    if (uid == null || !uid.startsWith(CHZZK_UID_PREFIX)) return Anonymous
    val channelId = uid.removePrefix(CHZZK_UID_PREFIX)
    return if (cachedSubMonth != null) {
        Entitlement(true, cachedSubMonth, channelId)
    } else {
        Entitlement(true, null, channelId, resolved = false)
    }
}

/**
 * 갱신을 한 줄로 세우는 핵심 로직. Firebase를 모르므로 단위 테스트로 구동한다.
 *
 * 갱신이 겹치면 늦게 끝난 옛 결과가 새 결과를 덮을 수 있어서 [Mutex]로 직렬화하고,
 * 토큰을 기다린 사이 유저가 바뀌었으면 그 결과는 버린다(바뀐 쪽 갱신이 뒤따른다).
 */
internal class EntitlementTracker(
    initial: Entitlement,
    private val currentUid: suspend () -> String?,
    private val claims: suspend (uid: String, force: Boolean) -> Map<String, Any?>,
    private val cached: (uid: String) -> Int?,
    private val remember: (uid: String, subMonth: Int) -> Unit,
) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<Entitlement> = _state.asStateFlow()
    private val lock = Mutex()

    suspend fun refresh(force: Boolean) = lock.withLock {
        val uid = currentUid()
        if (uid == null) {
            _state.value = Anonymous
            return@withLock
        }
        try {
            val result = entitlementOf(uid, claims(uid, force))
            if (currentUid() != uid) return@withLock // 기다리는 사이 유저가 바뀌었다
            _state.value = result
            if (result.signedIn && result.subMonth != null) remember(uid, result.subMonth)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (currentUid() != uid) return@withLock
            val now = _state.value
            // 이미 이 유저의 값이 있으면 (오프라인이면 캐시된 클레임) 그대로 둔다.
            if (!(now.signedIn && now.channelId == uid.removePrefix(CHZZK_UID_PREFIX))) {
                _state.value = fallbackEntitlement(uid, cached(uid))
            }
        }
    }
}

/**
 * 지금 세션의 로그인·구독 상태. 토큰이 바뀔 때마다 갱신된다.
 *
 * 마지막으로 안 구독 개월수를 uid별로 기기에 저장해 둔다. 오프라인으로 앱을 열어도
 * 구독자를 잠그지 않기 위해서다. 캐시도 없으면 [Entitlement.resolved]가 false다.
 */
@Singleton
class EntitlementRepository @Inject constructor(
    private val auth: FirebaseAuth,
    @ApplicationContext context: Context,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("miya_entitlement", Context.MODE_PRIVATE)

    private fun cachedOf(uid: String): Int? = if (prefs.contains(uid)) prefs.getInt(uid, 0) else null

    private val tracker = EntitlementTracker(
        initial = fallbackEntitlement(auth.currentUser?.uid, auth.currentUser?.uid?.let(::cachedOf)),
        currentUid = { auth.currentUser?.uid },
        claims = { _, force -> auth.currentUser?.getIdToken(force)?.await()?.claims ?: emptyMap() },
        cached = ::cachedOf,
        remember = { uid, month -> prefs.edit().putInt(uid, month).apply() },
    )

    val entitlement: StateFlow<Entitlement> = tracker.state

    init {
        auth.addIdTokenListener(FirebaseAuth.IdTokenListener { appScope.launch { tracker.refresh(false) } })
    }

    /** 이 uid의 구독 개월수 캐시를 지운다. 내 기록 지우기에서 쓴다. */
    fun forget(uid: String) {
        prefs.edit().remove(uid).apply()
    }

    /** 토큰을 다시 읽어 상태를 낸다. [force]면 서버에서 새로 받는다. 실패하면 이전 값을 둔다. */
    suspend fun refreshClaims(force: Boolean) = tracker.refresh(force)
}
