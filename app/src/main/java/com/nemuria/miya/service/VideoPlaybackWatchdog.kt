package com.nemuria.miya.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 영상 알람이 소리 없이 지나가는 것을 막는 감시자.
 *
 * 영상은 Surface가 필요해 AlarmActivity만 재생할 수 있는데, 그 Activity는
 * 알림의 fullScreenIntent로 뜨므로 **뜬다는 보장이 없다**. 방해금지 설정,
 * 제조사의 공격적인 프로세스 종료, 잠금화면 정책에서 헤드업 알림으로 끝날 수 있다.
 *
 * 그래서 서비스는 영상 알람을 시작할 때 이 감시자를 켜고, Activity가 [onVideoStarted]로
 * 보고하지 않으면 [timeoutMs] 뒤에 알람음으로 폴백한다. Activity가 뜨긴 했지만
 * 복호화나 재생에 실패했다면 [onVideoFailed]로 즉시 폴백을 앞당긴다.
 *
 * 폴백은 어떤 경로로도 한 번만 실행된다.
 */
class VideoPlaybackWatchdog(
    private val scope: CoroutineScope,
    private val timeoutMs: Long,
    private val onFallback: () -> Unit,
) {
    private var timerJob: Job? = null
    private var started = false
    private var fallbackFired = false

    /** 감시 시작. 영상 알람일 때만 호출한다. */
    fun start() {
        if (started) return
        started = true
        timerJob = scope.launch {
            delay(timeoutMs)
            fireFallback()
        }
    }

    /** Activity가 영상 재생을 시작했다. 타이머를 멈춘다. */
    fun onVideoStarted() {
        timerJob?.cancel()
        timerJob = null
    }

    /** 영상을 재생할 수 없다(파일 없음·복호화 실패·상한 초과·플레이어 오류). 즉시 폴백. */
    fun onVideoFailed() {
        timerJob?.cancel()
        timerJob = null
        fireFallback()
    }

    /** 알람이 꺼졌다. 더 이상 감시하지 않는다. */
    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        fallbackFired = true
    }

    private fun fireFallback() {
        if (fallbackFired) return
        fallbackFired = true
        onFallback()
    }
}
