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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.data.repository.LoginStatus
import com.nemuria.miya.data.repository.MemberUi
import com.nemuria.miya.domain.model.Entitlement
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val LoginNotice = "치지직 채널 id와 구독 정보를 저장해요. 설정에서 언제든 지울 수 있어요."
private const val LoginFailedText = "로그인하지 못했어요. 다시 시도해 주세요"

/**
 * 설정 > 계정. 치지직 로그인은 선택이다 — 하지 않아도 앱은 지금처럼 쓴다.
 *
 * 닉네임은 보여 주지 않는다. 서버가 치지직 채널 이름을 저장하지도 돌려주지도 않아서다.
 */
@Composable
fun AccountSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val entitlement by viewModel.entitlement.collectAsState()
    val member by viewModel.member.collectAsState()
    val loginStatus by viewModel.loginStatus.collectAsState()
    val lastCheckedAt by viewModel.lastCheckedAt.collectAsState()
    val busy by viewModel.accountBusy.collectAsState()
    val message by viewModel.accountMessage.collectAsState()

    AccountContent(
        state = AccountState(
            entitlement = entitlement,
            member = member,
            loginStatus = loginStatus,
            loginAvailable = viewModel.loginAvailable,
            lastCheckedAt = lastCheckedAt,
            busy = busy,
            message = message,
        ),
        onBack = onBack,
        onLogin = {
            viewModel.dismissLoginFailure()
            viewModel.startLogin(context)
        },
        onRefresh = viewModel::refreshAccount,
        onLogout = viewModel::logout,
        onDelete = viewModel::deleteMyData,
    )
}

/** 계정 화면이 그리는 값 전부. 프리뷰가 뷰모델 없이 그릴 수 있게 모았다. */
private data class AccountState(
    val entitlement: Entitlement,
    val member: MemberUi?,
    val loginStatus: LoginStatus,
    val loginAvailable: Boolean,
    val lastCheckedAt: Long?,
    val busy: AccountAction?,
    val message: String?,
)

@Composable
private fun AccountContent(
    state: AccountState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MiyaTheme.colors
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "계정", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        if (!state.entitlement.signedIn) {
            val loggingIn = state.loginStatus == LoginStatus.InProgress
            SettingsRow(
                title = "치지직으로 로그인",
                description = when {
                    !state.loginAvailable -> "준비 중이에요"
                    loggingIn -> "로그인하는 중이에요"
                    else -> null
                },
                titleColor = if (state.loginAvailable && !loggingIn) colors.primary else colors.inkMuted,
                showArrow = state.loginAvailable && !loggingIn,
                onClick = if (state.loginAvailable && !loggingIn) onLogin else null,
            )
            InlineText(LoginNotice, colors.inkMuted)
            if (state.loginStatus == LoginStatus.Failed) InlineText(LoginFailedText, colors.primary)
        } else {
            SettingsRow(title = "치지직 계정으로 로그인됨")
            SettingsRow(
                title = "구독",
                value = subscriptionStatusText(state.member, state.entitlement),
                description = grantText(state.member, state.entitlement),
            )
            SettingsRow(
                title = "지금 확인",
                description = state.lastCheckedAt?.let { "마지막 확인 ${formatCheckedAt(it)}" }
                    ?: "치지직에서 구독 정보를 다시 받아와요",
                value = if (state.busy == AccountAction.Refreshing) "확인 중…" else null,
                showArrow = state.busy == null,
                onClick = if (state.busy == null) onRefresh else null,
            )

            SettingsSectionHeader(title = "계정 관리")
            SettingsRow(
                title = "로그아웃",
                description = "이 기기에서만 로그아웃해요. 알람과 받아 둔 파일은 그대로예요.",
                value = if (state.busy == AccountAction.LoggingOut) "로그아웃 중…" else null,
                onClick = if (state.busy == null) onLogout else null,
            )
            SettingsRow(
                title = "내 기록 지우기",
                description = "서버에 저장된 채널 id와 구독 정보를 지우고 로그아웃해요.",
                value = if (state.busy == AccountAction.Deleting) "지우는 중…" else null,
                onClick = if (state.busy == null) ({ confirmDelete = true }) else null,
            )
        }

        state.message?.let { InlineText(it, colors.primary) }

        // 하단 탭에 마지막 줄이 가리지 않게 띄운다.
        Spacer(Modifier.height(120.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            title = { Text("내 기록을 지울까요?", color = colors.ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "서버에 저장된 치지직 채널 id와 구독 정보를 지우고 로그아웃해요. " +
                        "알람과 받아 둔 파일은 기기에 그대로 남아요.",
                    color = colors.inkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("지우기", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("취소", color = colors.inkMuted) }
            },
        )
    }
}

@Composable
private fun InlineText(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

/**
 * 구독 상태 한 줄. 회원 문서를 먼저 보고, 아직 못 읽었으면 클레임으로 대신한다.
 */
internal fun subscriptionStatusText(member: MemberUi?, entitlement: Entitlement): String {
    val months = if (member != null) {
        member.subMonth.takeIf { member.subscribed } ?: 0
    } else {
        entitlement.subMonth ?: 0
    }
    return if (months > 0) "구독 ${months}개월째" else "구독 중이 아니에요"
}

/** 운영자가 준 권한으로 실제 구독보다 많이 열려 있으면 그 개월수를 알려 준다. */
private fun grantText(member: MemberUi?, entitlement: Entitlement): String? {
    val effective = entitlement.subMonth ?: return null
    val actual = member?.let { if (it.subscribed) it.subMonth else 0 } ?: return null
    return if (effective > actual) "구독자 테마는 ${effective}개월 기준으로 열려요" else null
}

private val CheckedAtFormat = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)

private fun formatCheckedAt(ms: Long): String =
    CheckedAtFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

// =================================================================
// 프리뷰
// =================================================================

private val PreviewSignedOut = AccountState(
    entitlement = Entitlement(false, null, null),
    member = null,
    loginStatus = LoginStatus.Failed,
    loginAvailable = true,
    lastCheckedAt = null,
    busy = null,
    message = null,
)

@Preview(showBackground = true, name = "계정 — 로그인 전", heightDp = 640)
@Composable
private fun AccountSignedOutPreview() {
    MiyaTheme { AccountContent(PreviewSignedOut, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, name = "계정 — 로그인 후", heightDp = 640)
@Composable
private fun AccountSignedInPreview() {
    MiyaTheme {
        AccountContent(
            PreviewSignedOut.copy(
                entitlement = Entitlement(true, 5, "abc"),
                member = MemberUi(subscribed = true, subMonth = 5, tier = "TIER_1", followDate = null),
                loginStatus = LoginStatus.Idle,
                lastCheckedAt = 1_765_000_000_000,
            ),
            {}, {}, {}, {}, {},
        )
    }
}
