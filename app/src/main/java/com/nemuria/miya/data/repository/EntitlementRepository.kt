package com.nemuria.miya.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.Entitlement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

private const val CHZZK_UID_PREFIX = "chzzk_"

/**
 * Auth 토큰의 클레임을 [Entitlement]로 바꾼다.
 *
 * 치지직 유저(uid `chzzk_{channelId}`)만 로그인으로 친다. `subMonth` 클레임이 아직 없으면
 * 로그인은 했지만 구독하지 않은 것(0개월)이다. 클레임 숫자는 Long·Double 어느 쪽으로
 * 풀려도 읽는다.
 */
internal fun entitlementOf(uid: String?, claims: Map<String, Any?>): Entitlement {
    if (uid == null || !uid.startsWith(CHZZK_UID_PREFIX)) return Entitlement(false, null, null)
    val subMonth = (claims["subMonth"] as? Number)?.toInt() ?: 0
    return Entitlement(true, subMonth, uid.removePrefix(CHZZK_UID_PREFIX))
}

/**
 * 지금 세션의 로그인·구독 상태. 토큰이 바뀔 때마다 갱신된다.
 *
 * 오프라인이면 토큰 갱신이 실패하므로 마지막 값(캐시된 클레임)을 그대로 둔다.
 */
@Singleton
class EntitlementRepository @Inject constructor(
    private val auth: FirebaseAuth,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _entitlement = MutableStateFlow(Entitlement(false, null, null))
    val entitlement: StateFlow<Entitlement> = _entitlement.asStateFlow()

    init {
        auth.addIdTokenListener(FirebaseAuth.IdTokenListener { appScope.launch { refreshClaims(false) } })
    }

    /** 토큰을 다시 읽어 상태를 낸다. [force]면 서버에서 새로 받는다. 실패하면 이전 값을 둔다. */
    suspend fun refreshClaims(force: Boolean) {
        val user = auth.currentUser
        if (user == null) {
            _entitlement.value = Entitlement(false, null, null)
            return
        }
        runCatching { user.getIdToken(force).await().claims }
            .onSuccess { _entitlement.value = entitlementOf(user.uid, it) }
    }
}
