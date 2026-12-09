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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 방송 시작 푸시(FCM 토픽) 구독을 방송 알림 설정에 맞춘다.
 *
 * 켜면 토큰을 만들어 토픽을 구독하고, 끄면 구독을 풀고 토큰까지 지운다.
 * 끈 동안에는 구글 서버와 이어진 것이 남지 않는다. 토큰은 읽지도 기록하지도 않는다.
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

    /** 실제 구독 상태가 [enabled]와 맞으면 true. 실패하면 예외를 삼키고 false. */
    suspend fun reconcile(enabled: Boolean): Boolean {
        return mutex.withLock {
            prefs.edit().putBoolean(KEY_WANTED, enabled).putBoolean(KEY_SYNCED, false).apply()
            val ok = try {
                val messaging = FirebaseMessaging.getInstance()
                if (enabled) {
                    messaging.isAutoInitEnabled = true
                    messaging.subscribeToTopic(TOPIC).await()
                } else {
                    messaging.unsubscribeFromTopic(TOPIC).await()
                    messaging.deleteToken().await()
                    messaging.isAutoInitEnabled = false
                }
                true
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
    }
}
