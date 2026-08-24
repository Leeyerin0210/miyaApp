package com.nemuria.miya.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 테마의 글꼴 설정을 따르는 텍스트 컴포넌트입니다.
 * [GhanaText]는 강조 제목 등에 사용되며, 테마가 GOTHIC일 때 Ghana Chocolate 글꼴을 사용합니다.
 */
@Composable
fun GhanaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge, // 기본 테마 스타일 참조
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style, // MiyaTheme에서 결정된 typography를 그대로 따름
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
    )
}

/**
 * 테마의 글꼴 설정을 따르는 텍스트 컴포넌트입니다.
 * [HeirText]는 일반 본문이나 소제목 등에 사용되며, 테마가 GOTHIC일 때 Heir of Light 글꼴을 사용합니다.
 */
@Composable
fun HeirText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge, // 기본 테마 스타일 참조
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style, // MiyaTheme에서 결정된 typography를 그대로 따름
        color = color,
        // 받아 놓고 넘기지 않아 조용히 무시되던 자리다. GhanaText는 넘기고
        // 있었으므로, 같은 인자를 준 두 컴포넌트가 서로 다르게 보였다.
        fontSize = fontSize,
        fontWeight = fontWeight,
    )
}

@Composable
fun GothicCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MiyaTheme.colors

    Card(
        modifier = modifier.shadow(
            elevation = 8.dp,
            shape = RoundedCornerShape(8.dp),
            clip = false,
        ),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = colors.surface,
        ),
        // 테두리 두께를 살짝 늘리고, Primary 색상을 은은하게 섞어 검은 배경에서도 경계를 명확히 함
        border = BorderStroke(0.8.dp, colors.primary.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            content()
        }
    }
}

// =================================================================
// 프리뷰
//
// 두 글꼴 컴포넌트는 테마의 fontType을 따르므로, 프리뷰에서는 기본 글꼴로
// 보인다. 글꼴 자체를 확인하려면 기기에서 테마를 바꿔 봐야 한다.
// =================================================================

@Preview(showBackground = true, name = "제목 글꼴")
@Composable
private fun GhanaTextPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            GhanaText(text = "미야와 함께한", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            GhanaText(text = "658일째", fontSize = 40.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Preview(showBackground = true, name = "본문 글꼴")
@Composable
private fun HeirTextPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            HeirText(text = "2024.10.25부터 함께했어요", fontSize = 14.sp)
        }
    }
}

@Preview(showBackground = true, name = "고딕 카드")
@Composable
private fun GothicCardPreview() {
    MiyaTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            GothicCard {
                GhanaText(text = "카드 제목", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                HeirText(text = "카드 본문입니다.", fontSize = 14.sp)
            }
        }
    }
}
