package com.nemuria.miya.service

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.nemuria.miya.data.push.LiveKeyStore
import com.nemuria.miya.domain.model.LiveAlarmAction
import com.nemuria.miya.domain.model.LiveAlarmDecider
import com.nemuria.miya.domain.model.LiveStartMessage
import com.nemuria.miya.domain.repository.BroadcastSettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime
import javax.inject.Inject

@AndroidEntryPoint
class MiyaMessagingService : FirebaseMessagingService() {

    @Inject lateinit var broadcastSettingsRepository: BroadcastSettingsRepository
    @Inject lateinit var liveKeyStore: LiveKeyStore

    override fun onNewToken(token: String) {
        // 토큰은 우리 서버로 보내지 않는다. 토픽 구독만 쓰므로 알 필요가 없고,
        // 기록하지도 않는다.
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val msg = LiveStartMessage.parse(message.data) ?: return

        // 메시지 처리 제한(약 10초) 안이라 여기서 막고 읽어도 된다.
        val (settings, windows) = runBlocking(Dispatchers.IO) {
            broadcastSettingsRepository.getSettings().first() to
                broadcastSettingsRepository.getDndWindows().first()
        }

        val action = LiveAlarmDecider.decide(
            msg = msg,
            lastHandledKey = liveKeyStore.last(),
            settings = settings,
            windows = windows,
            now = LocalDateTime.now(),
            nowMillis = System.currentTimeMillis(),
        )
        Log.d("MiyaLive", "방송 시작 푸시: action=$action")

        when (action) {
            LiveAlarmAction.FULLSCREEN -> startOrFallback(
                start = {
                    AlarmServiceLauncher.start(
                        this, LIVE_ALARM_ID, "미야 방송 시작: ${msg.title}", settings.voiceId, null, 0,
                    )
                },
                fallback = { showNotification(msg.title) },
            )
            LiveAlarmAction.NOTIFICATION -> showNotification(msg.title)
            LiveAlarmAction.IGNORE -> return
        }
        liveKeyStore.save(msg.liveKey)
    }

    // 알림 표시가 실패해도(채널·권한 문제 등) FCM 처리기가 죽지 않게 한다. 예외는 종류만 남긴다.
    private fun showNotification(title: String) {
        runCatching { LiveNotifier.show(this, title) }
            .onFailure { Log.w("MiyaLive", "방송 시작 알림 표시 실패: ${it.javaClass.simpleName}") }
    }
}
