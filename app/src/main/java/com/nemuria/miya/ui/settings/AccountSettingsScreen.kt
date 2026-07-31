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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.theme.MiyaTheme

/** 위험한 동작이라 다른 줄과 색으로 구분한다. */
private val DangerColor = Color(0xFFD32F2F)

@Composable
fun AccountSettingsScreen(
    viewModel: AccountViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val account by viewModel.account.collectAsState()
    val message by viewModel.message.collectAsState()

    var showInfo by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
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

        SettingsRow(
            title = "계정 정보",
            description = "이메일, 이름 등 계정 정보를 확인합니다.",
            showArrow = true,
            onClick = { showInfo = true },
        )

        // 구글 계정은 비밀번호가 미야 쪽에 없다. 눌러도 할 수 있는 게 없으니 감춘다.
        if (!account.isGoogleAccount) {
            SettingsRow(
                title = "비밀번호 변경",
                description = "계정 비밀번호를 변경합니다.",
                showArrow = true,
                onClick = { viewModel.sendPasswordResetEmail() },
            )
        }

        SettingsRow(
            title = "로그아웃",
            description = "현재 계정에서 로그아웃합니다.",
            showArrow = true,
            onClick = { confirmSignOut = true },
        )

        SettingsRow(
            title = "계정 삭제",
            description = "계정과 모든 데이터를 삭제합니다.",
            titleColor = DangerColor,
            showArrow = true,
            onClick = { confirmDelete = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = colors.surface,
            title = { Text("계정 정보", color = colors.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("이메일: ${account.email.ifBlank { "없음" }}", color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    Text("이름: ${account.displayName.ifBlank { "없음" }}", color = colors.ink)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "로그인 수단: ${if (account.isGoogleAccount) "구글 계정" else "이메일"}",
                        color = colors.ink,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("닫기", color = colors.primary) }
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = colors.surface,
            title = { Text("로그아웃할까요?", color = colors.ink, fontWeight = FontWeight.Bold) },
            text = { Text("다시 로그인하면 받은 테마와 목소리는 그대로 있습니다.", color = colors.inkMuted) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    viewModel.signOut(onSignedOut)
                }) { Text("로그아웃", color = colors.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("취소", color = colors.inkMuted) }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            title = { Text("계정을 삭제할까요?", color = DangerColor, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "받은 테마와 목소리, 만든 알람이 모두 사라집니다. 되돌릴 수 없습니다.",
                    color = colors.inkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteAccount(onSignedOut)
                }) { Text("삭제", color = DangerColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("취소", color = colors.inkMuted) }
            },
        )
    }

    // 재설정 메일 발송 결과나 삭제 실패 사유를 조용히 삼키지 않는다.
    val currentMessage = message
    if (currentMessage != null) {
        AlertDialog(
            onDismissRequest = { viewModel.consumeMessage() },
            containerColor = colors.surface,
            text = { Text(currentMessage, color = colors.ink) },
            confirmButton = {
                TextButton(onClick = { viewModel.consumeMessage() }) {
                    Text("확인", color = colors.primary)
                }
            },
        )
    }
}
