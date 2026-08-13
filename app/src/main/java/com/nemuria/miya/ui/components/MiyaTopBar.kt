package com.nemuria.miya.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 상단바와 그 아래 첫 내용 사이의 간격.
 *
 * 화면마다 12/16/16/24dp로 달라서, 제목은 같은 높이에 있는데 그 아래가
 * 화면마다 다른 곳에서 시작했다. 한 값으로 모은다.
 */
val TopBarGap = 12.dp

/**
 * 화면 상단 제목줄.
 *
 * 예전에는 다섯 화면이 각자 상단바를 만들어서 제목 크기가 20/24/36sp 세 종류,
 * 색이 ink와 primary 두 종류였고, 언어도 한글("알람", "설정")과 영어
 * ("Voice Shop", "Weekly Schedule")가 섞여 있었다. 한 곳에 모아 둔다.
 *
 * [onBack]이 null이면 화살표를 그리지 않는다. 바텀 탭 최상위 화면에는 돌아갈
 * 곳이 없다 — 실제로 예전에는 스케줄과 마이에 화살표가 달려 있었고 누르면 홈으로
 * 튀었다. 하위 화면이 생기면 그때 넘긴다.
 *
 * 가로 여백은 일부러 갖지 않는다. 화면 컨테이너가 주는 가로 패딩을 그대로 따라야
 * 제목과 그 아래 카드가 같은 선에 선다. 컨테이너 패딩은 네 화면 모두 20dp로
 * 맞춰 뒀다(예전에는 알람만 20dp, 나머지는 16dp였다).
 */
@Composable
fun MiyaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MiyaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "뒤로가기",
                tint = colors.primary,
                modifier = Modifier
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBack,
                    ),
            )
            Spacer(modifier = Modifier.size(12.dp))
        }
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
        )
        // 제목과 액션 사이를 밀어내 액션이 항상 오른쪽 끝에 붙게 한다.
        Spacer(modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            content = actions,
        )
    }
}

// =================================================================
// 프리뷰
//
// 가로 여백을 일부러 갖지 않는 컴포넌트라, 프리뷰에서도 화면 컨테이너를
// 흉내 내 20dp를 밖에서 준다.
// =================================================================

@Preview(showBackground = true, name = "상단바 — 최상위 화면")
@Composable
private fun MiyaTopBarPreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(horizontal = 20.dp)) {
            MiyaTopBar(title = "알람")
        }
    }
}

@Preview(showBackground = true, name = "상단바 — 뒤로가기와 액션")
@Composable
private fun MiyaTopBarWithActionsPreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(horizontal = 20.dp)) {
            MiyaTopBar(
                title = "알람 설정",
                onBack = {},
                actions = {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "설정",
                        tint = MiyaTheme.colors.primary,
                        modifier = Modifier.size(24.dp),
                    )
                },
            )
        }
    }
}
