package com.nemuria.miya.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 지금 알람이 울리는 중인지. 서비스가 쓰고, 알람 화면이 읽는다.
 *
 * 알람을 멈추는 길은 화면의 "알람 끄기" 말고도 여럿이다 — 알림의 끄기 동작,
 * 설정한 자동 종료 시간, 미루기. 그 경로들은 서비스만 멈춘다. 화면은 자기가
 * 멈춘 게 아니면 그대로 남았고, **영상 알람은 소리까지 화면이 내므로 자동
 * 종료가 걸려도 계속 울렸다.** 화면이 이 신호를 보고 스스로 닫는다.
 *
 * 프로세스 안에서만 쓰는 값이라 저장하지 않는다. 프로세스가 죽으면 서비스도
 * 알림도 함께 사라지므로 꺼진 상태에서 시작하는 것이 맞다.
 */
@Singleton
class AlarmSession @Inject constructor() {

    private val _ringing = MutableStateFlow(false)
    val ringing: StateFlow<Boolean> = _ringing.asStateFlow()

    fun start() {
        _ringing.value = true
    }

    fun stop() {
        _ringing.value = false
    }
}
