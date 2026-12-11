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
    onBack: (() -> Unit)?,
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
            value = "로그인한 경우만 저장",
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
 * 개인정보 처리방침. 무엇을 처리하고, 무엇을 받지 않는지 밝힌다.
 *
 * 처음에는 방송 알림의 FCM 푸시 토큰 때문에 짧은 방침을 뒀다(`docs/superpowers/specs/
 * 2026-12-09-chzzk-live-alarm-design.md` §7). 치지직 로그인이 들어오면서 **로그인한 사람에
 * 한해** 우리 서버(Firestore `members/{uid}`)에 치지직 채널 id와 구독 정보가 저장된다.
 * 그래서 첫 문장도 "이름·연락처는 저장하지 않는다"로 좁혀 사실에 맞췄다
 * (`docs/superpowers/specs/2026-12-09-chzzk-login-subscriber-design.md` §8).
 *
 * **이 화면의 문구는 코드가 실제로 하는 일과 묶여 있다.** 저장 필드는
 * `functions/src/fanLogin.ts`의 `newMemberDoc`과 `memberSync.ts`가 정한다. 필드를 더하거나,
 * 장기 미사용 회원을 자동으로 지우는 함수를 넣거나, 정보를 새로 내보내는 SDK(크래시 리포팅,
 * Analytics)를 더하면 여기도 함께 고친다. 지금은 자동 삭제가 없어서 "내 기록 지우기 전까지
 * 보관"이라고 적었다.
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
            text = "이 앱은 이름·연락처 같은 개인정보를 저희 서버에 저장하지 않습니다. 치지직으로 로그인한 경우에만 치지직 채널 id와 구독 정보를 저장합니다.",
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
    "로그인은 선택입니다. 로그인하지 않아도 알람과 기본 테마, 방송 알림을 모두 쓸 수 " +
        "있습니다. 이름·이메일·전화번호·생년월일을 묻지 않고, 위치·연락처·사진·마이크·카메라에 " +
        "접근하지 않습니다. 광고 식별자와 사용 기록 분석(Analytics)도 쓰지 않습니다.\n\n" +
        "처리하는 정보\n" +
        "· 모든 이용자: 익명 세션 id(Firebase 인증). 앱을 처음 열 때 만들어지는 무작위 " +
        "값이며 사람을 알아볼 수 있는 정보와 연결되지 않습니다.\n" +
        "· 모든 이용자 중 방송 알림을 켠 경우: 기기의 푸시 토큰과 전송에 필요한 기기 " +
        "정보(Firebase 클라우드 메시징).\n" +
        "· 치지직으로 로그인한 경우에만: 치지직 채널 id, 구독 여부·구독 개월 수·구독 " +
        "티어, 팔로우 날짜, 구독 개월수로 정한 잠금 해제 단계, 가입 시각과 마지막 로그인 시각, 정보를 마지막으로 " +
        "확인한 시각. 운영자가 직접 권한을 준 경우에는 그 권한과 기한, 사유도 함께 " +
        "기록합니다. 닉네임은 저장하지 않습니다.\n\n" +
        "정보 출처\n" +
        "로그인한 분의 채널 id는 네이버 치지직에서 받아 옵니다. 구독 여부·개월 수·티어와 " +
        "팔로우 날짜는 미야 채널의 구독자·팔로워 정보에서 로그인한 분의 것만 골라 " +
        "저장하고, 나머지 구독자·팔로워의 정보는 저장하지 않고 버립니다.\n\n" +
        "목적\n" +
        "· 익명 세션 id: 테마와 목소리를 받을 때 앱을 거친 요청인지 확인합니다.\n" +
        "· 푸시 토큰: 미야의 방송이 시작됐다는 알림을 보냅니다.\n" +
        "· 치지직 로그인 정보: 구독자 전용 테마와 목소리를 열어 주고, 홈의 \"함께한 " +
        "날\" 계산에 팔로우 날짜를 씁니다. 서비스를 제공하는 데 필요한 처리라서 별도 " +
        "동의 대신 이 화면과 로그인 화면에서 알려 드립니다.\n\n" +
        "보관\n" +
        "· 익명 세션 id는 Firebase 인증에 기한 없이 남습니다. 다른 어떤 기록과도 " +
        "연결되지 않습니다.\n" +
        "· 푸시 토큰은 저희 서버에 저장하지 않습니다. Google이 알림 전송을 위해 " +
        "보관하며, 방송 알림을 끄면 앱이 토큰을 무효로 만듭니다.\n" +
        "· 치지직 로그인 정보는 \"내 기록 지우기\"를 하시기 전까지 보관합니다. 지우면 " +
        "서버에 있는 기록과 로그인 계정이 함께 삭제됩니다.\n" +
        "· 로그인 중간에 만드는 일회용 티켓은 5분 뒤 만료되며 곧 삭제됩니다.\n\n" +
        "처리 위탁과 국외 이전\n" +
        "Google LLC(미국 등)의 Firebase에서 위 정보를 보관·처리합니다. 푸시 토큰은 " +
        "방송 알림을 켤 때 Google로 전송되고, 치지직 로그인 정보는 로그인할 때부터 " +
        "Google 서버에 저장됩니다.\n\n" +
        "거부하는 방법과 내 정보 지우기\n" +
        "· 로그인하지 않으면 치지직 정보는 저장되지 않습니다. 구독자 전용 테마와 " +
        "목소리만 쓸 수 없고 나머지 기능은 그대로입니다.\n" +
        "· 설정 > 계정에서 \"내 기록 지우기\"를 누르면 서버의 기록을 바로 지웁니다. " +
        "로그아웃만 하면 기록은 서버에 남습니다. 열람이나 삭제를 이메일로 요청하셔도 " +
        "됩니다.\n" +
        "· 설정 > 방송 알림에서 알림을 끄면 푸시 토큰이 더는 쓰이지 않습니다. 방송 " +
        "알림은 직접 켠 서비스 알림이며 광고나 홍보 푸시는 보내지 않습니다.\n\n" +
        "기기 안에만 있는 것\n" +
        "만든 알람과 앱 설정, 받아 둔 목소리·영상, 홈의 날짜 계산에 쓰는 기준 날짜, " +
        "로그인 뒤 확인해 둔 구독 상태의 사본은 기기 안에만 있습니다. 목소리와 영상은 " +
        "암호화해 보관하고, 클라우드 백업과 기기 간 전송에서 제외합니다.\n\n" +
        "앱을 삭제하면 기기에 있던 것은 함께 사라집니다. 로그인한 분은 앱을 지우기 전에 " +
        "\"내 기록 지우기\"를 하셔야 서버의 기록도 지워집니다. 받아 둔 목소리·영상만 " +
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
