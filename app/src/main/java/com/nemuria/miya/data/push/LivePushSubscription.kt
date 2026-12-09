package com.nemuria.miya.data.push

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 방송 시작 푸시(FCM 토픽) 구독을 방송 알림 설정에 맞춘다.
 *
 * 켜면 토큰을 만들어 토픽을 구독하고, 끄면 구독을 풀고 토큰까지 지운다.
 * 끈 동안에는 구글 서버와 이어진 것이 남지 않는다. 토큰은 읽지도 기록하지도 않는다.
 *
 * 한 번도 켠 적이 없거나 이미 끄기를 마쳤으면 Firebase를 아예 부르지 않는다
 * ([shouldSkipReconcile]). 구독 해제조차 내부에서 토큰을 만들기 때문이다.
 * 켠 상태는 매번 맞춘다. 이 설정 파일은 자동 백업으로 다른 기기에 되살아날 수 있어
 * "맞춰 둠" 기록만 믿고 건너뛰면 새 기기에서 구독이 영영 빠진다.
 */
@Singleton
class LivePushSubscription @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(LiveKeyStore.PREFS, Context.MODE_PRIVATE)

    private val _pending = MutableStateFlow(
        prefs.contains(KEY_WANTED) && !prefs.getBoolean(KEY_SYNCED, true),
    )

    // 호출이 겹치면 Firebase 작업이 뒤섞여 마지막 호출과 다른 상태가 남을 수 있다. 한 줄로 세운다.
    private val mutex = Mutex()

    /** 마지막 [reconcile]이 원하는 상태에 닿지 못했으면 true. 설정 화면이 "연결 대기 중"을 보인다. */
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    /**
     * 실제 구독 상태가 [enabled]와 맞으면 true. 실패하거나 [TIMEOUT_MS] 안에 끝나지 않으면
     * 예외를 삼키고 false.
     *
     * 오프라인이면 FCM SDK가 구독 작업을 줄 세워 두고 Task가 끝나지 않는다. 그래서 기다리기 전에
     * [pending]을 먼저 올리고, 시간 제한을 넘기면 맞추지 못한 것으로 둔다. 줄 선 작업은 나중에
     * 끝날 수 있고, 다음 호출(앱을 켤 때 등)이 다시 맞춘다.
     */
    suspend fun reconcile(enabled: Boolean): Boolean {
        return mutex.withLock {
            val wanted = if (prefs.contains(KEY_WANTED)) prefs.getBoolean(KEY_WANTED, false) else null
            val synced = prefs.getBoolean(KEY_SYNCED, false)
            if (shouldSkipReconcile(enabled, wanted, synced)) {
                _pending.value = false
                return@withLock true
            }

            prefs.edit().putBoolean(KEY_WANTED, enabled).putBoolean(KEY_SYNCED, false).apply()
            _pending.value = true
            val ok = try {
                withTimeoutOrNull(TIMEOUT_MS) {
                    val messaging = FirebaseMessaging.getInstance()
                    if (enabled) {
                        messaging.isAutoInitEnabled = true
                        messaging.subscribeToTopic(TOPIC).await()
                    } else {
                        // 토큰을 지운 뒤 자동 초기화가 새 토큰을 만들지 않도록 먼저 끈다.
                        messaging.isAutoInitEnabled = false
                        messaging.unsubscribeFromTopic(TOPIC).await()
                        messaging.deleteToken().await()
                    }
                    true
                } ?: run {
                    Log.w(TAG, "푸시 구독 상태를 시간 안에 맞추지 못했다 (enabled=$enabled)")
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "푸시 구독 상태를 맞추지 못했다 (enabled=$enabled)", e)
                false
            }
            // 그사이 다른 호출이 원하는 상태를 바꿨다면 이 결과는 낡았다.
            if (prefs.getBoolean(KEY_WANTED, enabled) == enabled) {
                prefs.edit().putBoolean(KEY_SYNCED, ok).apply()
                _pending.value = !ok
            }
            ok
        }
    }

    companion object {
        const val TOPIC = "miya_live"
        private const val TAG = "LivePush"
        private const val KEY_WANTED = "wanted_enabled"
        private const val KEY_SYNCED = "wanted_synced"
        private const val TIMEOUT_MS = 15_000L
    }
}

/**
 * Firebase를 부르지 않고 넘어가도 되는지.
 *
 * 끄려는데 한 번도 켠 적이 없거나([wanted]가 null), 이미 끄기를 마쳤으면(false이고 [synced]) 건너뛴다.
 * 켜려는 경우는 늘 맞춘다(클래스 설명 참고).
 */
internal fun shouldSkipReconcile(enabled: Boolean, wanted: Boolean?, synced: Boolean): Boolean =
    !enabled && (wanted == null || (wanted == false && synced))
