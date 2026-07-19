package com.nemuria.miya.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/** 온보딩 5단계: 권한 요청 다음, 첫 알람 생성을 유도하는 전체화면 CTA. */
@Composable
fun FirstAlarmCtaScreen(
    onCreateFirstAlarm: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "이제 첫 알람을 만들어볼까?",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceA,
                textAlign = TextAlign.Center,
            )
            Text(
                modifier = Modifier.padding(top = 8.dp),
                text = "미야 목소리로 매일 아침을 깨워줄게",
                fontSize = 14.sp,
                color = colors.neutral,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onCreateFirstAlarm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.background,
                ),
                shape = RoundedCornerShape(50),
            ) {
                Text("첫 알람 만들기", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text(
                text = "나중에 할게",
                modifier = Modifier
                    .padding(top = 16.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSkip,
                    ),
                fontSize = 14.sp,
                color = colors.neutral.copy(alpha = 0.7f),
            )
        }
    }
}
