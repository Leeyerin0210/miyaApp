package com.nemuria.miya.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 알람이 울리는 중인지를 서비스와 알람 화면이 함께 보는 신호.
 *
 * 화면은 이 값이 꺼지는 것을 보고 스스로 닫는다. 이 신호가 없으면 자동 종료나
 * 알림의 "알람 끄기"로 서비스만 멈추고, 영상 알람은 화면에서 계속 재생된다.
 */
class AlarmSessionTest {

    @Test
    fun `처음에는 울리는 알람이 없다`() {
        assertFalse(AlarmSession().ringing.value)
    }

    @Test
    fun `알람이 시작하면 켜지고 멈추면 꺼진다`() {
        val session = AlarmSession()
        session.start()
        assertTrue(session.ringing.value)
        session.stop()
        assertFalse(session.ringing.value)
    }

    @Test
    fun `이미 멈춘 알람을 또 멈춰도 꺼진 채로 있는다`() {
        // 자동 종료와 유저의 끄기가 겹쳐 들어올 수 있다.
        val session = AlarmSession()
        session.start()
        session.stop()
        session.stop()
        assertFalse(session.ringing.value)
    }

    @Test
    fun `멈춘 뒤 다음 알람이 오면 다시 켜진다`() {
        // 서비스 인스턴스는 재사용된다. 앞 알람의 꺼짐이 다음 알람까지 따라가면
        // 새로 뜬 화면이 곧바로 닫힌다.
        val session = AlarmSession()
        session.start()
        session.stop()
        session.start()
        assertTrue(session.ringing.value)
    }
}
