package com.nemuria.miya.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun GradientDivider(
    gradientColors: List<Color>,
    thickness: Dp = 2.dp,
    isVertical: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val brush =
        if (isVertical) {
            Brush.verticalGradient(colors = gradientColors)
        } else {
            Brush.horizontalGradient(
                colors = gradientColors,
            )
        }

    if (isVertical) {
        Spacer(
            modifier =
                modifier
                    .fillMaxHeight()
                    .width(thickness)
                    .background(
                        brush = brush,
                    ),
        )
        return
    }
    Spacer(
        modifier =
            modifier
                .fillMaxWidth()
                .height(thickness)
                .background(
                    brush = brush,
                ),
    )
}

// =================================================================
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "구분선 — 가로")
@Composable
private fun GradientDividerPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            GradientDivider(
                gradientColors = listOf(
                    Color.Transparent,
                    MiyaTheme.colors.primary,
                    Color.Transparent,
                ),
            )
        }
    }
}

@Preview(showBackground = true, name = "구분선 — 세로", widthDp = 80, heightDp = 80)
@Composable
private fun GradientDividerVerticalPreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(16.dp).size(48.dp)) {
            GradientDivider(
                gradientColors = listOf(
                    Color.Transparent,
                    MiyaTheme.colors.primary,
                    Color.Transparent,
                ),
                isVertical = true,
            )
        }
    }
}