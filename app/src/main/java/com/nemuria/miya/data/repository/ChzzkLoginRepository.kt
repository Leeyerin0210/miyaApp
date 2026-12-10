package com.nemuria.miya.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.model.LoginCallback
import com.nemuria.miya.domain.model.LoginLink
import com.nemuria.miya.domain.repository.AuthRepository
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
    val tier: String?,
    /** 치지직 팔로우 날짜. 서버가 받은 문자열 그대로다. */
    val followDate: String?,
)

/** "지금 확인"의 결과. [syncedAtMs]는 서버가 구독 정보를 마지막으로 받아 온 시각이다. */
data class RefreshResult(
    val subMonth: Int,
    val subscribed: Boolean,
    val syncedAtMs: Long?,
    /** 서버가 치지직에서 새로 받아 오지 못해 예전 값을 돌려줬다. */
    val stale: Boolean,
)

/** 로그아웃은 됐지만 익명 세션을 다시 만들지 못했다. 앱을 다시 열면 [AuthRepository]가 다시 만든다. */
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
 * 로그아웃하거나 기록을 지우면 [AuthRepository.ensureSignedIn]으로 익명 세션에 돌아간다.
 * 보안 규칙이 모든 읽기에 세션을 요구하기 때문이다.
 */
@Singleton
class ChzzkLoginRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions,
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository,
    private val entitlementRepository: EntitlementRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    // 로그인을 마칠 때까지만 두는 값. 백업에서 뺀다(backup_rules.xml).
    private val prefs = context.getSharedPreferences("miya_login", Context.MODE_PRIVATE)
    private val random = SecureRandom()

    private val _loginStatus = MutableStateFlow<LoginStatus>(LoginStatus.Idle)
    val loginStatus: StateFlow<LoginStatus> = _loginStatus.asStateFlow()

    private val _lastCheckedAt = MutableStateFlow<Long?>(null)

    /** 마지막 "지금 확인"이 알려 준 서버의 구독 정보 시각. 아직 확인하지 않았으면 null. */
    val lastCheckedAt: StateFlow<Long?> = _lastCheckedAt.asStateFlow()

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

    /** 딥링크 콜백을 앱 스코프에서 마무리한다. 화면이 사라져도 끝까지 간다. */
    fun onCallback(cb: LoginCallback) {
        if (cb == LoginCallback.NotOurs) return
        _loginStatus.value = LoginStatus.InProgress
        appScope.launch {
            _loginStatus.value = if (complete(cb).isSuccess) LoginStatus.Idle else LoginStatus.Failed
        }
    }

    /** 실패 안내를 닫는다. */
    fun dismissFailure() {
        if (_loginStatus.value == LoginStatus.Failed) _loginStatus.value = LoginStatus.Idle
    }

    /**
     * state가 저장한 값과 같은지 보고 티켓을 바꿔 로그인한다.
     * 결과와 상관없이 저장한 verifier·state는 지운다 — 한 번의 시도에만 쓴다.
     */
    suspend fun complete(cb: LoginCallback): Result<Unit> {
        val storedState = prefs.getString(KEY_STATE, null)
        val verifier = prefs.getString(KEY_VERIFIER, null)
        clearPending()
        if (cb !is LoginCallback.Ticket) return Result.failure(IllegalStateException("login failed"))
        if (storedState == null || verifier == null || storedState != cb.state) {
            return Result.failure(IllegalStateException("state mismatch"))
        }
        return runCatching {
            val data = functions.getHttpsCallable("redeemLoginTicket")
                .call(mapOf("ticket" to cb.ticket, "verifier" to verifier))
                .await()
                .getData() as? Map<*, *>
            val token = data?.get("customToken") as? String ?: error("no custom token")
            auth.signInWithCustomToken(token).await()
            _lastCheckedAt.value = null
            entitlementRepository.refreshClaims(force = true)
            Unit
        }.onFailure { Log.w(TAG, "치지직 로그인 실패", it) } // 티켓·verifier는 남기지 않는다
    }

    /** 로그아웃하고 익명 세션으로 돌아간다. 익명 세션을 못 만들면(오프라인) [SessionLostException]. */
    suspend fun logout(): Result<Unit> {
        auth.signOut()
        _lastCheckedAt.value = null
        return authRepository.ensureSignedIn().recoverCatching { throw SessionLostException(it) }
    }

    /** 서버의 회원 기록과 Auth 사용자를 지우고 익명 세션으로 돌아간다. */
    suspend fun deleteMyData(): Result<Unit> = runCatching {
        functions.getHttpsCallable("deleteMyData").call().await()
    }.fold(
        onSuccess = { logout() },
        onFailure = { Result.failure(it) },
    )

    /** 서버에 구독 정보를 다시 받아 오게 하고, 바뀐 클레임을 읽는다. */
    suspend fun refreshNow(): Result<RefreshResult> = runCatching {
        val data = functions.getHttpsCallable("refreshNow").call().await().getData() as? Map<*, *>
            ?: error("no data")
        val result = RefreshResult(
            subMonth = (data["subMonth"] as? Number)?.toInt() ?: 0,
            subscribed = data["subscribed"] as? Boolean ?: false,
            syncedAtMs = (data["syncedAt"] as? Number)?.toLong(),
            stale = data["stale"] as? Boolean ?: false,
        )
        _lastCheckedAt.value = result.syncedAtMs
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
            trySend(
                MemberUi(
                    subscribed = snap.getBoolean("subscribed") ?: false,
                    subMonth = snap.getLong("subMonth")?.toInt() ?: 0,
                    tier = snap.getString("tier"),
                    followDate = snap.getString("followDate"),
                ),
            )
        }
        awaitClose { registration.remove() }
    }

    private fun clearPending() {
        prefs.edit().remove(KEY_STATE).remove(KEY_VERIFIER).apply()
    }

    private companion object {
        const val TAG = "MiyaLogin"
        const val KEY_STATE = "state"
        const val KEY_VERIFIER = "verifier"
        const val CHZZK_UID_PREFIX = "chzzk_"
    }
}
