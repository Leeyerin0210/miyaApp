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
            title = "개인정보 처리 안내",
            value = "저장하지 않음",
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
 * 짧은 개인정보 처리방침. 무엇을 처리하고, 무엇을 받지 않는지 밝힌다.
 *
 * 방송 알림을 FCM 토픽으로 보내면서 "수집하지 않음"만으로는 부족해졌다. 앱에 넣은 FCM SDK가
 * 알림을 켠 기기의 푸시 토큰을 Google로 보내므로, 보수적으로 읽으면 Google이 수탁자가
 * 되고 처리방침·위탁·국외 이전 고지가 따라온다(개인정보 보호법 §26·§28의8·§30).
 * 공식 해석이 없는 회색지대라 필수 항목을 갖춘 짧은 방침을 두기로 했다
 * (`docs/superpowers/specs/2026-12-09-chzzk-live-alarm-design.md` §7).
 *
 * 그래도 "우리 서버에는 아무것도 저장하지 않는다"는 여전히 참이다 — 토큰은 토픽
 * 구독에만 쓰이고 우리에게 오지 않는다(`MiyaMessagingService.onNewToken`은 비어 있다).
 *
 * **이 화면의 문구는 코드가 실제로 하는 일과 묶여 있다.** 토큰이나 식별정보를 우리
 * 서버에 저장하는 기능(토큰 등록, 사연 보내기, 문의 폼)이나 정보를 새로 내보내는
 * SDK(크래시 리포팅, Analytics)를 더하면 여기부터 거짓이 된다.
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
            title = "개인정보 처리 안내",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(TopBarGap))

        Text(
            text = "이 앱은 이름·연락처 같은 개인정보를 저희 서버에 저장하지 않습니다.",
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
        "처리하는 정보\n" +
        "· 익명 세션 id(Firebase 인증): 앱을 처음 열 때 만들어지는 무작위 값입니다. " +
        "사람을 알아볼 수 있는 정보와 연결되지 않습니다.\n" +
        "· 기기의 푸시 토큰과 전송에 필요한 기기 정보(Firebase 클라우드 메시징): " +
        "방송 알림을 켠 경우에만 만들어집니다.\n\n" +
        "목적\n" +
        "익명 세션 id는 테마와 목소리를 받을 때 앱을 거친 요청인지 확인하는 데 씁니다. " +
        "푸시 토큰은 미야의 방송이 시작됐다는 알림을 보내는 데 씁니다.\n\n" +
        "보관\n" +
        "· 익명 세션 id는 Firebase 인증에 기한 없이 남습니다. 다른 어떤 기록과도 " +
        "연결되지 않고, 앱을 지우면 다시 쓰이지 않습니다.\n" +
        "· 푸시 토큰은 저희에게 오지 않고 저희 서버에도 저장하지 않습니다. Google이 " +
        "알림 전송을 위해 보관합니다. 방송 알림을 끄면 앱이 토큰을 무효로 만들어 " +
        "더는 알림이 오지 않습니다(오프라인이면 다음에 앱을 켤 때).\n" +
        "· 이름·연락처 같은 개인정보는 처음부터 받지 않으므로 저장하는 곳도 " +
        "없습니다.\n\n" +
        "처리 위탁과 국외 이전\n" +
        "Google LLC(미국 등)가 위 목적으로 처리합니다. 푸시 토큰은 방송 알림을 켤 때 " +
        "Google로 전송되고, 알림을 끄면 전송이 멈춥니다.\n\n" +
        "거부하는 방법\n" +
        "설정 > 방송 알림에서 알림을 끄면 됩니다. 그러면 방송 시작 알림만 받지 못하고, " +
        "다른 기능은 그대로 쓸 수 있습니다. 익명 세션 id는 테마와 목소리를 받는 데 " +
        "필요해 끌 수 없습니다. 방송 알림은 직접 켠 서비스 알림이며, " +
        "광고나 홍보 푸시는 보내지 않습니다.\n\n" +
        "기기 안에만 있는 것\n" +
        "만든 알람과 앱 설정, 받아 둔 미야의 목소리·영상은 기기 안에만 있습니다. " +
        "목소리와 영상은 암호화해 보관하고, 클라우드 백업과 기기 간 전송에서 " +
        "제외합니다.\n\n" +
        "서버에는 유저별 기록을 두지 않습니다. 앱은 미야가 올린 테마와 목소리를 " +
        "받아오기만 하고, 무엇을 받았는지도 무엇을 쓰고 있는지도 서버에 적지 " +
        "않습니다.\n\n" +
        "앱을 삭제하면 기기에 있던 것은 함께 사라집니다. 받아 둔 목소리·영상만 " +
        "지우려면 설정 > 저장 공간에서 할 수 있습니다.\n\n" +
        "개인정보 보호책임자\n" +
        "네무리아 미야 운영팀 · nemuriamiya@gmail.com\n" +
        "궁금한 점이나 요청은 이 메일로 보내 주세요."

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
