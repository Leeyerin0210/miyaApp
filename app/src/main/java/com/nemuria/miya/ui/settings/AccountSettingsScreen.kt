package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
private const val AgeConfirmText = "만 14세 이상입니다"

/**
 * 치지직 로그인 줄을 누를 수 있는가. 만 14세 미만의 개인정보는 처리하지 않으므로
 * (처리방침 4절) 로그인 전에 나이를 확인받는다. 확인은 저장하지 않고 화면마다 다시 받는다.
 */
internal fun loginEnabled(available: Boolean, loggingIn: Boolean, ageConfirmed: Boolean): Boolean =
    available && !loggingIn && ageConfirmed

/** 로그인 줄 아래 안내. 막힌 이유가 여럿이면 앞의 것을 보인다. */
internal fun loginDescription(available: Boolean, loggingIn: Boolean, ageConfirmed: Boolean): String? = when {
    !available -> "준비 중이에요"
    loggingIn -> "로그인하는 중이에요"
    !ageConfirmed -> "만 14세 이상만 로그인할 수 있어요"
    else -> null
}

/**
 * 설정 > 계정. 치지직 로그인은 선택이다 — 하지 않아도 앱은 지금처럼 쓴다.
 *
 * 닉네임은 보여 주지 않는다. 서버가 치지직 채널 이름을 저장하지도 돌려주지도 않아서다.
 */
@Composable
fun AccountSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: (() -> Unit)?,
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
    onBack: (() -> Unit)?,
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
            var ageConfirmed by rememberSaveable { mutableStateOf(false) }
            val enabled = loginEnabled(state.loginAvailable, loggingIn, ageConfirmed)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = ageConfirmed, role = Role.Checkbox, onValueChange = { ageConfirmed = it })
                    .padding(horizontal = 8.dp),
            ) {
                Checkbox(
                    checked = ageConfirmed,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = colors.primary, uncheckedColor = colors.inkMuted),
                    modifier = Modifier.padding(12.dp),
                )
                Text(AgeConfirmText, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
            }
            SettingsRow(
                title = "치지직으로 로그인",
                description = loginDescription(state.loginAvailable, loggingIn, ageConfirmed),
                titleColor = if (enabled) colors.primary else colors.inkMuted,
                showArrow = enabled,
                onClick = if (enabled) onLogin else null,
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
                member = MemberUi(subscribed = true, subMonth = 5, tier = 1, followDate = null),
                loginStatus = LoginStatus.Idle,
                lastCheckedAt = 1_765_000_000_000,
            ),
            {}, {}, {}, {}, {},
        )
    }
}
