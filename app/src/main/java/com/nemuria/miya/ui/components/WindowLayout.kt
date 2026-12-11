package com.nemuria.miya.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * 화면을 두 칸으로 나눌 만큼 창이 넓고 높은지.
 *
 * 폭은 머티리얼의 medium 기준(600dp)을 따른다. 펼친 폴더블(갤럭시 폴드 약 670dp,
 * 픽셀 폴드 약 850dp)과 태블릿이 여기 든다. 높이도 보는 이유는 폰을 가로로 눕힌 경우다.
 * 폭은 넘어도 높이가 400dp 안팎이라, 나누면 왼쪽 칸에 달력이 다 들어가지 않는다.
 * 접은 폴더블과 보통 폰은 지금처럼 한 칸이다.
 */
internal fun isTwoPaneWindow(widthDp: Int, heightDp: Int): Boolean =
    widthDp >= TWO_PANE_MIN_WIDTH_DP && heightDp >= TWO_PANE_MIN_HEIGHT_DP

private const val TWO_PANE_MIN_WIDTH_DP = 600
private const val TWO_PANE_MIN_HEIGHT_DP = 560

/** 지금 창이 두 칸 배치를 쓸지. 폴더블을 접고 펴면 구성이 바뀌어 다시 계산된다. */
@Composable
fun rememberIsTwoPaneWindow(): Boolean {
    val configuration = LocalConfiguration.current
    return isTwoPaneWindow(configuration.screenWidthDp, configuration.screenHeightDp)
}
