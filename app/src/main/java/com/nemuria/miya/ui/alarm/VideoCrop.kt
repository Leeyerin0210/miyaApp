package com.nemuria.miya.ui.alarm

/**
 * 영상을 화면에 놓는 자리. 모두 픽셀이다.
 *
 * [offsetX]·[offsetY]는 화면 좌상단 기준으로 밀 거리이며 0 이하다 —
 * 영상이 화면보다 크고, 밀어서 어느 부분을 보일지 정하기 때문이다.
 */
data class VideoPlacement(
    val width: Int,
    val height: Int,
    val offsetX: Int,
    val offsetY: Int,
)

/**
 * 영상을 화면에 꽉 채우되(cover) 초점이 가능한 한 중앙에 오도록 놓는다.
 *
 * 늘리지 않는다. 종횡비를 지킨 채 화면을 덮을 만큼 키우고, 넘치는 부분은
 * 호출자가 잘라낸다. 어느 부분이 남을지를 초점이 정한다.
 *
 * 초점은 "가능한 한 중앙에"이지 "무조건 중앙"이 아니다. 가장자리에 찍힌
 * 초점을 곧이곧대로 중앙에 두면 반대쪽에 검은 여백이 생기므로, 화면을 계속
 * 덮는 범위 안으로 당긴다.
 *
 * 영상 크기를 아직 모르면(0 이하) 화면을 그대로 채운다. 크롭을 포기하더라도
 * 재생은 지킨다 — 알람이 조용히 지나가는 것이 최악이다.
 */
fun placeVideo(
    videoWidth: Int,
    videoHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
    focusX: Float,
    focusY: Float,
): VideoPlacement {
    if (videoWidth <= 0 || videoHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
        return VideoPlacement(screenWidth, screenHeight, 0, 0)
    }

    val scale = maxOf(
        screenWidth.toFloat() / videoWidth,
        screenHeight.toFloat() / videoHeight,
    )
    val width = Math.round(videoWidth * scale)
    val height = Math.round(videoHeight * scale)

    return VideoPlacement(
        width = width,
        height = height,
        offsetX = offsetFor(screenWidth, width, focusX),
        offsetY = offsetFor(screenHeight, height, focusY),
    )
}

/**
 * 한 축의 밀 거리.
 *
 * 최솟값을 [minOf]로 한 번 더 감싸는 이유는 반올림 때문이다. 표시 크기가
 * 화면과 같아지는 경계에서 1픽셀 모자라면 범위가 뒤집혀 [coerceIn]이 던진다.
 */
private fun offsetFor(screenSize: Int, displaySize: Int, focus: Float): Int {
    val centered = Math.round(screenSize / 2f - focus.coerceIn(0f, 1f) * displaySize)
    return centered.coerceIn(minOf(screenSize - displaySize, 0), 0)
}
