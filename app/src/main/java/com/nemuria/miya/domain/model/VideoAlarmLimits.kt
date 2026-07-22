package com.nemuria.miya.domain.model

/**
 * 영상 알람의 길이·용량 상한.
 *
 * 재생 시 파일 전체를 메모리에서 복호화하므로(디스크에 평문을 만들지 않기 위해)
 * 용량이 곧 RAM 사용량이다. 저사양 기기에서도 안전한 선으로 20MB를 잡았다.
 *
 * 관리자 웹 업로드 시점과 앱 재생 직전, 두 곳에서 검사한다. 앱 쪽 검사는
 * 관리자 검증을 우회한 문서에 대한 방어다.
 */
object VideoAlarmLimits {
    const val MAX_DURATION_SEC = 30
    const val MAX_BYTES = 20L * 1024 * 1024

    fun isDurationAllowed(seconds: Int): Boolean = seconds in 1..MAX_DURATION_SEC

    fun isSizeAllowed(bytes: Long): Boolean = bytes in 1..MAX_BYTES
}

/** 이 알람이 영상 알람인가. 빈 문자열은 목소리 알람으로 취급한다. */
val MiyaAlarm.isVideoAlarm: Boolean
    get() = !videoId.isNullOrBlank()
