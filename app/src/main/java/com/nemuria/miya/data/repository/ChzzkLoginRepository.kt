package com.nemuria.miya.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.CallbackDecision
import com.nemuria.miya.domain.model.LoginCallback
import com.nemuria.miya.domain.model.LoginLink
import com.nemuria.miya.ui.ChzzkLinks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** `members/{uid}` 중 앱이 보여 주는 값. 닉네임은 서버가 저장하지 않아 없다. */
data class MemberUi(
    val subscribed: Boolean,
    val subMonth: Int,
    /** 구독 티어. 서버는 숫자로 쓴다. */
    val tier: Int?,
    /** 치지직 팔로우 날짜. 서버가 받은 문자열 그대로다. */
    val followDate: String?,
)

/**
 * `members/{uid}` 문서 값을 [MemberUi]로 옮긴다. 스냅샷 리스너 안에서 불리므로 타입이
 * 어긋나도 던지지 않고 기본값을 쓴다 — 여기서 던지면 앱이 죽는다.
 */
internal fun memberUiOf(data: Map<String, Any?>): MemberUi = MemberUi(
    subscribed = data["subscribed"] as? Boolean ?: false,
    subMonth = (data["subMonth"] as? Number)?.toInt() ?: 0,
    tier = (data["tier"] as? Number)?.toInt(),
    followDate = data["followDate"] as? String,
)

/** "지금 확인"의 결과. [syncedAtMs]는 서버가 구독 정보를 마지막으로 받아 온 시각이다. */
data class RefreshResult(
    val subMonth: Int,
    val subscribed: Boolean,
    val syncedAtMs: Long?,
    /** 서버가 치지직에서 새로 받아 오지 못해 예전 값을 돌려줬다. */
    val stale: Boolean,
)

/**
 * 서버에서 기록을 지웠지만 익명 세션을 만들지 못했다. 서버가 Auth 사용자를 이미 지웠으므로
 * 이 기기의 치지직 세션은 쓸 수 없다. 앱을 다시 열면 세션 게이트가 익명 세션을 만든다.
 */
class SessionLostException(cause: Throwable) : Exception(cause)

/** 딥링크로 돌아온 로그인의 진행 상태. 계정 화면이 보여 준다. */
sealed interface LoginStatus {
    data object Idle : LoginStatus
    data object InProgress : LoginStatus
    data object Failed : LoginStatus
}

/**
 * 치지직 로그인과 계정 관리.
 *
 * 로그인은 브라우저를 한 번 거친다. [start]가 치지직 인증 화면을 열고, 서버 콜백이
 * `miya://auth`로 일회용 티켓을 돌려주면 [onCallback]이 그 티켓을 Firebase 커스텀
 * 토큰으로 바꿔 로그인한다. 티켓은 [start]에서 만든 verifier가 있어야만 바뀌므로,
 * 딥링크를 가로챈 다른 앱은 쓰지 못한다(PKCE). state 비교는 우리가 시작하지 않은
 * 콜백을 걸러 낸다(CSRF).
 *
 * 로그아웃하거나 기록을 지우면 signOut 없이 곧장 익명 로그인한다. Firebase는 익명이 아닌
 * 유저를 새 익명 유저로 바로 바꾸므로 세션이 비는 순간이 없다. 보안 규칙이 모든 읽기에
 * 세션을 요구해서, 세션이 비면 열려 있던 리스너가 닫히고 다시 열리지 않는다.
 */
@Singleton
class ChzzkLoginRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions,
    private val firestore: FirebaseFirestore,
    private val entitlementRepository: EntitlementRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    // 로그인 중인 verifier·state와 uid별 마지막 확인 시각. 백업에서 뺀다(backup_rules.xml).
    private val prefs = context.getSharedPreferences("miya_login", Context.MODE_PRIVATE)
    private val random = SecureRandom()

    private val _loginStatus = MutableStateFlow<LoginStatus>(LoginStatus.Idle)
    val loginStatus: StateFlow<LoginStatus> = _loginStatus.asStateFlow()

    private val checkedAtChanged = MutableStateFlow(0)

    /** 지금 유저가 마지막 "지금 확인"에서 받은 서버의 구독 정보 시각. 아직 확인하지 않았으면 null. */
    val lastCheckedAt: Flow<Long?> = combine(currentUid(), checkedAtChanged) { uid, _ -> uid?.let(::checkedAtOf) }

    /** 클라이언트 id가 빌드에 들어 있어야 로그인할 수 있다. */
    val isAvailable: Boolean get() = ChzzkLinks.FAN_CLIENT_ID.isNotEmpty()

    /** verifier와 state를 저장하고 치지직 인증 화면을 연다. */
    fun start(context: Context) {
        if (!isAvailable) return
        val pkce = LoginLink.newPkce(random)
        // 브라우저로 넘어간 사이 앱이 죽어도 콜백에서 읽을 수 있게 바로 쓴다.
        prefs.edit().putString(KEY_STATE, pkce.state).putString(KEY_VERIFIER, pkce.verifier).commit()
        _loginStatus.value = LoginStatus.Idle
        val url = LoginLink.authorizeUrl(ChzzkLinks.FAN_CLIENT_ID, ChzzkLinks.AUTH_REDIRECT_URI, pkce.state)
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            clearPending()
            _loginStatus.value = LoginStatus.Failed
        }
    }

    /**
     * 딥링크 콜백을 받는다. 우리가 시작한 로그인이 아니면 저장한 값을 건드리지 않고 false.
     * 우리 것이면 저장한 값을 지우고(한 번만 쓴다) 앱 스코프에서 마무리한 뒤 true.
     */
    fun onCallback(cb: LoginCallback): Boolean {
        val decision = LoginLink.decideCallback(prefs.getString(KEY_STATE, null), cb)
        if (decision == CallbackDecision.Ignore) return false
        val verifier = prefs.getString(KEY_VERIFIER, null)
        clearPending()
        if (decision !is CallbackDecision.Redeem || verifier == null) {
            _loginStatus.value = LoginStatus.Failed
            return true
        }
        _loginStatus.value = LoginStatus.InProgress
        appScope.launch {
            // 화면이 사라져도 끝까지 간다.
            val ok = redeem(decision.ticket, verifier).isSuccess
            _loginStatus.value = if (ok) LoginStatus.Idle else LoginStatus.Failed
            // 정기 동기화(30분)를 기다리지 않게 구독 정보를 한 번 받아 온다. 실패해도 로그인은 성공이다.
            if (ok) refreshNow()
        }
        return true
    }

    /** 실패 안내를 닫는다. */
    fun dismissFailure() {
        if (_loginStatus.value == LoginStatus.Failed) _loginStatus.value = LoginStatus.Idle
    }

    /** 티켓을 커스텀 토큰으로 바꿔 로그인하고 클레임을 새로 읽는다. */
    private suspend fun redeem(ticket: String, verifier: String): Result<Unit> = runCatching {
        val data = functions.getHttpsCallable("redeemLoginTicket")
            .call(mapOf("ticket" to ticket, "verifier" to verifier))
            .await()
            .getData() as? Map<*, *>
        val token = data?.get("customToken") as? String ?: error("no custom token")
        auth.signInWithCustomToken(token).await()
        entitlementRepository.refreshClaims(force = true)
        Unit
    }.onFailure { Log.w(TAG, "치지직 로그인 실패", it) } // 티켓·verifier는 남기지 않는다

    /**
     * 익명 세션으로 바꿔 로그아웃한다. 오프라인이라 실패하면 치지직 세션이 그대로 남는다 —
     * 세션 없는 상태를 만들지 않는다.
     */
    suspend fun logout(): Result<Unit> = signInAnonymously()

    /**
     * 서버의 회원 기록과 Auth 사용자를 지우고 익명 세션으로 바꾼다.
     *
     * 서버 삭제가 실패하면 아무것도 바뀌지 않는다. 삭제는 됐는데 익명 로그인이 실패하면
     * 이 기기의 치지직 세션은 이미 죽었으므로 한 번 더 시도하고, 그래도 안 되면
     * [SessionLostException]을 돌려준다.
     */
    suspend fun deleteMyData(): Result<Unit> {
        val uid = auth.currentUser?.uid
        runCatching { functions.getHttpsCallable("deleteMyData").call().await() }
            .onFailure { return Result.failure(it) }
        if (uid != null) {
            entitlementRepository.forget(uid)
            prefs.edit().remove(KEY_CHECKED_AT + uid).apply()
            checkedAtChanged.value++
        }
        return signInAnonymously()
            .recoverCatching { signInAnonymously().getOrThrow() }
            .recoverCatching { throw SessionLostException(it) }
    }

    private suspend fun signInAnonymously(): Result<Unit> = runCatching {
        auth.signInAnonymously().await()
        Unit
    }.onFailure { Log.w(TAG, "익명 세션으로 바꾸지 못함", it) }

    /** 서버에 구독 정보를 다시 받아 오게 하고, 바뀐 클레임을 읽는다. */
    suspend fun refreshNow(): Result<RefreshResult> = runCatching {
        val uid = auth.currentUser?.uid
        val data = functions.getHttpsCallable("refreshNow").call().await().getData() as? Map<*, *>
            ?: error("no data")
        val result = RefreshResult(
            subMonth = (data["subMonth"] as? Number)?.toInt() ?: 0,
            subscribed = data["subscribed"] as? Boolean ?: false,
            syncedAtMs = (data["syncedAt"] as? Number)?.toLong(),
            stale = data["stale"] as? Boolean ?: false,
        )
        if (uid != null) {
            prefs.edit().apply {
                if (result.syncedAtMs != null) putLong(KEY_CHECKED_AT + uid, result.syncedAtMs) else remove(KEY_CHECKED_AT + uid)
            }.apply()
            checkedAtChanged.value++
        }
        entitlementRepository.refreshClaims(force = true)
        result
    }

    /** 지금 로그인한 치지직 회원의 문서. 익명이거나 문서가 없으면 null. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMember(): Flow<MemberUi?> = currentUid()
        .distinctUntilChanged()
        .flatMapLatest { uid ->
            if (uid == null || !uid.startsWith(CHZZK_UID_PREFIX)) flowOf(null) else memberDoc(uid)
        }

    private fun currentUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private fun memberDoc(uid: String): Flow<MemberUi?> = callbackFlow {
        val registration = firestore.collection("members").document(uid).addSnapshotListener { snap, error ->
            // 기록을 지운 직후엔 권한이 없어 오류가 난다. 없는 것으로 본다.
            if (error != null || snap == null || !snap.exists()) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(memberUiOf(snap.data.orEmpty()))
        }
        awaitClose { registration.remove() }
    }

    private fun checkedAtOf(uid: String): Long? =
        if (prefs.contains(KEY_CHECKED_AT + uid)) prefs.getLong(KEY_CHECKED_AT + uid, 0) else null

    private fun clearPending() {
        prefs.edit().remove(KEY_STATE).remove(KEY_VERIFIER).apply()
    }

    private companion object {
        const val TAG = "MiyaLogin"
        const val KEY_STATE = "state"
        const val KEY_VERIFIER = "verifier"
        const val KEY_CHECKED_AT = "checked_at_"
        const val CHZZK_UID_PREFIX = "chzzk_"
    }
}
