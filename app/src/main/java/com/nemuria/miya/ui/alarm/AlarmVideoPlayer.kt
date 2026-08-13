package com.nemuria.miya.ui.alarm

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.nemuria.miya.domain.model.VideoPlayback

/**
 * 복호화된 영상 바이트를 전체화면으로 재생한다.
 *
 * 소리도 여기서 함께 난다 — 서비스가 오디오를, 화면이 영상을 따로 재생하면
 * 두 플레이어가 어긋나 입모양이 맞지 않기 때문이다. 대신 화면이 뜨지 않는
 * 경우를 서비스의 [com.nemuria.miya.service.VideoPlaybackWatchdog]가 감시한다.
 *
 * 영상은 늘리지 않는다. 종횡비를 지킨 채 화면을 덮을 만큼 키우고 넘치는 부분을
 * 잘라내며, 어느 부분이 남을지를 [playback]의 초점이 정한다. 화면 크기가 바뀌면
 * (접기·펴기·회전) 다시 계산되므로 폴더블에서도 비율이 맞는다.
 *
 * 재생이 시작되면 [onStarted], 어떤 이유로든 실패하면 [onFailed]를 부른다.
 * 호출자는 이를 서비스에 전달해야 한다.
 */
@Composable
fun AlarmVideoPlayer(
    videoBytes: ByteArray,
    playback: VideoPlayback,
    onStarted: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var screenSize by remember { mutableStateOf(0 to 0) }
    var videoSize by remember { mutableStateOf(0 to 0) }

    val placement = placeVideo(
        videoWidth = videoSize.first,
        videoHeight = videoSize.second,
        screenWidth = screenSize.first,
        screenHeight = screenSize.second,
        focusX = playback.focusX,
        focusY = playback.focusY,
    )

    // 계산은 픽셀로 하고 배치 직전에 한 번만 Dp로 옮긴다. 중간에 단위를 섞으면
    // 밀도가 다른 기기에서 어긋난다.
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { screenSize = it.width to it.height },
    ) {
        AndroidView(
            modifier = with(density) {
                Modifier
                    .requiredSize(placement.width.toDp(), placement.height.toDp())
                    .offset(placement.offsetX.toDp(), placement.offsetY.toDp())
            },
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
                                        // 올라온 파일은 30초 이하라 전체 반복이 곧 원하는 동작이다.
                                        isLooping = true
                                        setOnVideoSizeChangedListener { _, width, height ->
                                            videoSize = width to height
                                        }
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
}
