package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.BuildConfig
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme

@Composable
fun InfoSettingsScreen(
    onBack: () -> Unit,
    onOpen: (SettingsRoute) -> Unit,
) {
    val colors = MiyaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "정보", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(title = "버전", value = BuildConfig.VERSION_NAME)

        SettingsRow(
            title = "개인정보",
            value = "수집하지 않음",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Privacy) },
        )

        SettingsRow(
            title = "오픈소스 라이선스",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.License) },
        )

        SettingsRow(
            title = "문의하기",
            showArrow = true,
            onClick = { onOpen(SettingsRoute.Contact) },
        )

        Spacer(Modifier.height(120.dp))
    }
}

/**
 * 무엇을 받지 않는지 밝히는 화면.
 *
 * 법이 요구해서 두는 것이 아니다. 개인정보를 수집하지 않으므로 처리방침을
 * 수립·공개할 의무가 없다(개인정보 보호법 §2 5호·§30은 개인정보처리자에게만
 * 걸린다). 그래도 적어 두는 이유는 셋이다 — 유저가 알람 앱에 계정이 없는 것을
 * 수상해하지 않게, 나중에 스토어에 올릴 때 그대로 쓸 수 있게, 그리고 "받지
 * 않는다"고 스스로 밝힌 기록을 남겨 두기 위해서.
 *
 * **이 화면의 문구는 코드가 실제로 하는 일과 묶여 있다.** 식별정보를 받는 기능을
 * 더하면(사연 보내기, 문의 폼, 푸시 토큰, 크래시 리포팅) 여기부터 거짓이 된다.
 */
@Composable
fun PrivacyInfoScreen(onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(
            title = "개인정보",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(TopBarGap))

        Text(
            text = "이 앱은 개인정보를 수집하지 않습니다.",
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = PRIVACY_BODY,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        Spacer(Modifier.height(120.dp))
    }
}

private const val PRIVACY_BODY =
    "회원가입도, 로그인도 없습니다. 이름·이메일·전화번호·생년월일을 묻지 않고, " +
        "위치·연락처·사진·마이크·카메라에 접근하지 않습니다. 광고 식별자와 " +
        "사용 기록 분석(Analytics)도 쓰지 않습니다.\n\n" +
        "만든 알람과 앱 설정, 받아 둔 미야의 목소리·영상은 기기 안에만 있습니다. " +
        "목소리와 영상은 암호화해 보관하고, 클라우드 백업과 기기 간 전송에서 " +
        "제외합니다.\n\n" +
        "서버에는 유저별 기록을 두지 않습니다. 앱은 미야가 올린 테마와 목소리를 " +
        "받아오기만 하고, 무엇을 받았는지도 무엇을 쓰고 있는지도 서버에 적지 " +
        "않습니다.\n\n" +
        "앱을 삭제하면 기기에 있던 것은 함께 사라집니다. 받아 둔 목소리·영상만 " +
        "지우려면 설정 > 저장 공간에서 할 수 있습니다."

/** 주소가 아직 없을 때. 아무 일도 일어나지 않는 것처럼 보이지 않게 알린다. */
@Composable
fun NotReadyDialog(onDismiss: () -> Unit) {
    val colors = MiyaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        text = { Text("아직 준비 중이에요. 조금만 기다려 주세요.", color = colors.ink) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("확인", color = colors.primary) }
        },
    )
}

// =================================================================
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "정보")
@Composable
private fun InfoSettingsScreenPreview() {
    MiyaTheme { InfoSettingsScreen(onBack = {}, onOpen = {}) }
}

@Preview(showBackground = true, name = "개인정보", heightDp = 720)
@Composable
private fun PrivacyInfoScreenPreview() {
    MiyaTheme { PrivacyInfoScreen(onBack = {}) }
}

@Preview(showBackground = true, name = "준비 중 안내")
@Composable
private fun NotReadyDialogPreview() {
    MiyaTheme { NotReadyDialog(onDismiss = {}) }
}
