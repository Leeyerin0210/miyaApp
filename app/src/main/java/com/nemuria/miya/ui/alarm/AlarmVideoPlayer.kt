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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.R
import com.nemuria.miya.domain.model.VideoPlayback
import com.nemuria.miya.ui.theme.MiyaTheme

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
/**
 * 내용물을 초점 기준으로 잘라 채우는 배치 껍데기.
 *
 * 안에 무엇을 넣든 같은 규칙으로 잘린다. 그래서 프리뷰에서는 영상 대신 이미지를
 * 넣어 볼 수 있고, 그때도 실제 배치 계산이 그대로 돈다 — 프리뷰용으로 레이아웃을
 * 따로 베껴 두면 진짜 화면과 곧 어긋난다.
 *
 * [contentWidth]·[contentHeight]는 내용물의 원래 픽셀 크기다. 아직 모르면 0을
 * 넘긴다 — 그때는 크롭 없이 화면을 그대로 채운다.
 *
 * [content]는 받은 Modifier를 자기 자신에 그대로 붙여야 한다.
 */
@Composable
fun FocusCropBox(
    contentWidth: Int,
    contentHeight: Int,
    playback: VideoPlayback,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    var screenSize by remember { mutableStateOf(0 to 0) }

    val placement = placeVideo(
        videoWidth = contentWidth,
        videoHeight = contentHeight,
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
        content(
            with(density) {
                Modifier
                    .requiredSize(placement.width.toDp(), placement.height.toDp())
                    .offset(placement.offsetX.toDp(), placement.offsetY.toDp())
            },
        )
    }
}

/**
 * @param volume 설정 화면의 알람 볼륨을 옮긴 배율(0~1). 영상 알람은 소리도 여기서
 *   나므로, 이 값을 주지 않으면 설정을 낮춰도 늘 최대 음량으로 울린다.
 */
@Composable
fun AlarmVideoPlayer(
    videoBytes: ByteArray,
    playback: VideoPlayback,
    onStarted: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    volume: Float = 1f,
) {
    var videoSize by remember { mutableStateOf(0 to 0) }
    // Surface가 만들어지는 시점은 설정을 다 읽은 뒤일 수도, 그 전일 수도 있다.
    // 준비가 끝나는 순간의 값을 읽도록 최신 값을 들고 있는다.
    val currentVolume by rememberUpdatedState(volume)

    FocusCropBox(
        contentWidth = videoSize.first,
        contentHeight = videoSize.second,
        playback = playback,
        modifier = modifier,
    ) { placementModifier ->
        AndroidView(
            modifier = placementModifier,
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
                                            it.setVolume(currentVolume, currentVolume)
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

// =================================================================
// 프리뷰
//
// 영상은 프리뷰에서 재생할 수 없지만, 잘리는 모양은 [FocusCropBox]가 정한다.
// 그 안에 이미지를 넣으면 실제 배치 코드를 그대로 태우면서 초점이 어디로
// 가는지 눈으로 볼 수 있다. 아래 셋은 같은 그림에 초점만 다르게 준 것이다.
// =================================================================

@Composable
private fun CropSample(playback: VideoPlayback) {
    // 세로로 긴 화면에 가로 그림을 넣은 상황을 흉내 낸다 — 좌우가 잘린다.
    FocusCropBox(contentWidth = 1600, contentHeight = 900, playback = playback) { placement ->
        Image(
            painter = painterResource(id = R.drawable.miya_login_default),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = placement,
        )
    }
}

@Preview(name = "크롭 — 가운데", widthDp = 200, heightDp = 420)
@Composable
private fun FocusCropCenterPreview() {
    MiyaTheme { CropSample(VideoPlayback(0.5f, 0.5f)) }
}

@Preview(name = "크롭 — 왼쪽 끝", widthDp = 200, heightDp = 420)
@Composable
private fun FocusCropLeftPreview() {
    MiyaTheme { CropSample(VideoPlayback(0f, 0.5f)) }
}

@Preview(name = "크롭 — 오른쪽 끝", widthDp = 200, heightDp = 420)
@Composable
private fun FocusCropRightPreview() {
    MiyaTheme { CropSample(VideoPlayback(1f, 0.5f)) }
}

@Preview(name = "크롭 — 펼친 폴드(가로)", widthDp = 420, heightDp = 320)
@Composable
private fun FocusCropWideScreenPreview() {
    MiyaTheme { CropSample(VideoPlayback(0.5f, 0.5f)) }
}
