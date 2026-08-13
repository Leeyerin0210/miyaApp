package com.nemuria.miya.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

/** 말풍선(헤드라인 + 서브카피 + 버튼 로우)이 렌더링되기 위해 화면에서 최소한으로 확보해야 하는 세로 공간. */
private val MIN_BUBBLE_SPACE = 160.dp

/**
 * 실제 화면 위 타겟 요소를 하이라이트 테두리로 가리키고, 그 위/아래에 말풍선을 띄우는 코치마크.
 * targetBounds가 null이면(타겟이 아직 레이아웃되지 않은 첫 프레임) 아무것도 그리지 않는다 —
 * 잘못된 위치에 말풍선이 잠깐 깜빡이는 것을 막기 위함.
 */
@Composable
fun CoachMarkOverlay(
    targetBounds: Rect?,
    headline: String,
    subcopy: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    onSkip: () -> Unit,
) {
    if (targetBounds == null) return
    val colors = MiyaTheme.colors
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val bubbleBelowTarget = targetBounds.center.y < screenHeightPx / 2f

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = Color.Black.copy(alpha = 0.45f))
            drawRoundRect(
                color = colors.primary,
                topLeft = targetBounds.topLeft,
                size = targetBounds.size,
                cornerRadius = CornerRadius(20f, 20f),
                style = Stroke(width = 4f),
            )
        }

        val bubbleAlignment = if (bubbleBelowTarget) Alignment.TopStart else Alignment.BottomStart
        val maxPadding = (maxHeight - MIN_BUBBLE_SPACE).coerceAtLeast(0.dp)
        val bubblePadding = with(density) {
            if (bubbleBelowTarget) {
                PaddingValues(top = (targetBounds.bottom + 16f).toDp().coerceIn(0.dp, maxPadding))
            } else {
                PaddingValues(bottom = (screenHeightPx - targetBounds.top + 16f).toDp().coerceIn(0.dp, maxPadding))
            }
        }

        Column(
            modifier = Modifier
                .align(bubbleAlignment)
                .padding(bubblePadding)
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .padding(20.dp),
        ) {
            Text(text = headline, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.ink)
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = subcopy, fontSize = 13.sp, color = colors.ink, lineHeight = 18.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "건너뛰기",
                    fontSize = 13.sp,
                    color = colors.inkMuted,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSkip,
                    ),
                )
                Button(
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(primaryButtonText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

// =================================================================
// 프리뷰
//
// targetBounds는 실제 화면에서 측정한 값이 들어온다. 프리뷰에서는 임의의
// 사각형을 넣어 말풍선이 어디에 붙는지만 본다.
// =================================================================

@Preview(showBackground = true, name = "코치마크 — 대상 있음", widthDp = 360, heightDp = 720)
@Composable
private fun CoachMarkOverlayPreview() {
    MiyaTheme {
        CoachMarkOverlay(
            targetBounds = Rect(60f, 400f, 300f, 520f),
            headline = "여기서 알람을 만들어요",
            subcopy = "미야의 목소리로 아침을 시작할 수 있어요",
            primaryButtonText = "알겠어요",
            onPrimaryClick = {},
            onSkip = {},
        )
    }
}

@Preview(showBackground = true, name = "코치마크 — 대상 없음", widthDp = 360, heightDp = 720)
@Composable
private fun CoachMarkOverlayNoTargetPreview() {
    MiyaTheme {
        CoachMarkOverlay(
            targetBounds = null,
            headline = "미야 앱에 오신 걸 환영해요",
            subcopy = "먼저 둘러볼까요?",
            primaryButtonText = "시작하기",
            onPrimaryClick = {},
            onSkip = {},
        )
    }
}
