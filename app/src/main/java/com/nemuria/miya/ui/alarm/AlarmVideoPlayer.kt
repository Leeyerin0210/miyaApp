package com.nemuria.miya.ui.alarm

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 복호화된 영상 바이트를 전체화면으로 재생한다.
 *
 * 소리도 여기서 함께 난다 — 서비스가 오디오를, 화면이 영상을 따로 재생하면
 * 두 플레이어가 어긋나 입모양이 맞지 않기 때문이다. 대신 화면이 뜨지 않는
 * 경우를 서비스의 [com.nemuria.miya.service.VideoPlaybackWatchdog]가 감시한다.
 *
 * 재생이 시작되면 [onStarted], 어떤 이유로든 실패하면 [onFailed]를 부른다.
 * 호출자는 이를 서비스에 전달해야 한다.
 */
@Composable
fun AlarmVideoPlayer(
    videoBytes: ByteArray,
    onStarted: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) { onDispose { } }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            SurfaceView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                holder.addCallback(
                    object : SurfaceHolder.Callback {
                        private var player: MediaPlayer? = null

                        override fun surfaceCreated(holder: SurfaceHolder) {
                            player = runCatching {
                                MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_ALARM)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                            .build(),
                                    )
                                    setDataSource(ByteArrayMediaDataSource(videoBytes))
                                    setDisplay(holder)
                                    isLooping = true
                                    setOnPreparedListener {
                                        it.start()
                                        onStarted()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        onFailed()
                                        true
                                    }
                                    prepareAsync()
                                }
                            }.getOrElse {
                                onFailed()
                                null
                            }
                        }

                        override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) = Unit

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            player?.runCatching {
                                if (isPlaying) stop()
                                release()
                            }
                            player = null
                        }
                    },
                )
            }
        },
    )
}
