package com.nemuria.miya.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 첫 실행에 세션을 만드는 동안 앱 본체를 덮는 화면.
 *
 * 로그인 화면이 아니다. 유저가 할 일은 없고 입력할 것도 없다. 두 번째 실행부터는
 * 세션이 이미 있어서 이 화면이 아예 뜨지 않는다.
 *
 * 그래도 화면이 필요한 이유는 첫 실행에 네트워크가 없을 때다. 세션이 없으면
 * 테마·목소리를 한 줄도 못 읽어 앱이 빈 껍데기로 보인다. 조용히 비어 있는 것보다
 * 왜 비었는지 말하고 다시 시도할 길을 주는 쪽이 낫다.
 */
@Composable
fun SignInGate(failed: Boolean, onRetry: () -> Unit) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (failed) {
            Text(
                text = "서버에 연결하지 못했어요.\n인터넷 연결을 확인하고 다시 시도해 주세요.",
                color = colors.ink,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.padding(top = 20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                Text("다시 시도")
            }
        } else {
            CircularProgressIndicator(color = colors.primary)
            Text(
                text = "미야를 불러오고 있어요",
                color = colors.inkMuted,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
    }
}

@Preview(showBackground = true, name = "연결 중")
@Composable
private fun SignInGateLoadingPreview() {
    MiyaTheme { SignInGate(failed = false, onRetry = {}) }
}

@Preview(showBackground = true, name = "연결 실패")
@Composable
private fun SignInGateFailedPreview() {
    MiyaTheme { SignInGate(failed = true, onRetry = {}) }
}
