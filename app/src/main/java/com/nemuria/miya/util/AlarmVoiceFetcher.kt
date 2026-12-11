package com.nemuria.miya.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.nemuria.miya.di.ApplicationScope
import com.nemuria.miya.domain.repository.AlarmRepository
import com.nemuria.miya.domain.repository.VoiceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 알람이 쓰는 목소리 파일을 기기에 받아 둔다.
 *
 * 알람은 울리는 순간 네트워크를 쓰지 않는다. 기기에 받아 둔 목소리만 틀고, 없으면
 * 기본 알람음으로 대신 울린다. 그래서 오프라인에서 저장한 알람은 미야 목소리 대신
 * 기본 알람음이 난다. 예전에는 알람 화면을 열어야만 받았으므로, 연결이 돌아와도
 * 그 화면을 다시 열기 전까지는 계속 기본 알람음이었다.
 *
 * 여기서는 연결이 생길 때마다(앱을 켤 때 연결돼 있으면 그때도) 켜진 알람의 목소리 중
 * 없는 것을 받는다.
 */
@Singleton
class AlarmVoiceFetcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmRepository: AlarmRepository,
    private val voiceRepository: VoiceRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    /** 연결이 짧게 끊겼다 붙으면 onAvailable이 겹쳐 온다. 같은 파일을 두 번 받지 않게 한 줄로 세운다. */
    private val mutex = Mutex()

    /**
     * [voiceId]를 기기에 받아 둔다. 이미 있거나, 목소리 목록에 없는 값(기본 알람음)이면 true.
     * 받지 못했으면 false — 이 알람은 연결되기 전까지 기본 알람음으로 울린다.
     */
    suspend fun ensure(voiceId: String): Boolean {
        val voice = runCatching { voiceRepository.getAllVoices().first() }
            .getOrNull()
            ?.firstOrNull { it.id == voiceId }
            ?: return true
        return mutex.withLock { runCatching { voiceRepository.downloadAndStoreVoice(voice) }.isSuccess }
    }

    /** 켜진 알람이 쓰는 목소리 중 기기에 없는 것을 받는다. 이미 있는 파일은 건너뛴다. */
    suspend fun fetchMissing() {
        val ids = runCatching { alarmRepository.getEnabledAlarms() }.getOrDefault(emptyList())
            .map { it.voiceId }
            .filter { it.isNotBlank() }
            .toSet()
        ids.forEach { id ->
            if (!ensure(id)) Log.i(TAG, "알람 목소리를 아직 받지 못했다: $id")
        }
    }

    /** 앱이 켜져 있는 동안 연결이 생길 때마다 [fetchMissing]을 부른다. 앱 시작 때 한 번 부른다. */
    fun watchNetwork() {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    appScope.launch { fetchMissing() }
                }
            })
        }.onFailure { Log.w(TAG, "연결 감시를 걸지 못했다", it) }
    }

    private companion object {
        const val TAG = "MiyaAlarm"
    }
}
