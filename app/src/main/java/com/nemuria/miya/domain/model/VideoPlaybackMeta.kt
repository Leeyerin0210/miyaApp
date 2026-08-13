package com.nemuria.miya.domain.model

/**
 * 재생에 필요한 값. 문서가 아니라 기기에서 읽는다.
 *
 * 알람이 울릴 때 AlarmActivity는 Firestore를 보지 않는다. 영상을 미리 받아
 * 두는 이유가 그것이므로, 초점도 파일 옆에 함께 적어 두어야 한다.
 */
data class VideoPlayback(val focusX: Float, val focusY: Float)

/** 초점을 모를 때는 가운데. 이 기능이 생기기 전에 받아 둔 영상이 여기로 온다. */
val DEFAULT_PLAYBACK = VideoPlayback(0.5f, 0.5f)

/**
 * `.meta` 파일 내용을 만든다.
 *
 * 값이 둘뿐이라 JSON을 쓰지 않는다. 쉼표로 나눈 한 줄이면 충분하고,
 * 파싱 실패가 곧 기본값이라 형식이 틀려도 알람은 계속 울린다.
 */
fun formatPlaybackMeta(playback: VideoPlayback): String =
    "${playback.focusX},${playback.focusY}"

/**
 * `.meta` 파일 내용을 읽는다. 어떤 이유로든 읽지 못하면 [DEFAULT_PLAYBACK].
 *
 * 던지지 않는다. 이 값은 알람이 울리는 길목에서 쓰이므로, 깨진 파일 하나가
 * 알람을 막아서는 안 된다.
 */
fun parsePlaybackMeta(raw: String?): VideoPlayback {
    val parts = raw?.split(",") ?: return DEFAULT_PLAYBACK
    if (parts.size != 2) return DEFAULT_PLAYBACK

    val x = parts[0].trim().toFloatOrNull() ?: return DEFAULT_PLAYBACK
    val y = parts[1].trim().toFloatOrNull() ?: return DEFAULT_PLAYBACK

    return VideoPlayback(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}
