package com.nemuria.miya.ui.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nemuria.miya.domain.model.AppUpdateInfo
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 새 버전이 있으면 띄우는 안내창. [enabled]는 세션이 생겼는지다.
 */
@Composable
fun AppUpdatePrompt(enabled: Boolean, viewModel: AppUpdateViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(enabled) { if (enabled) viewModel.startWatching() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onReturnedFromSettings() }

    val info = state.info ?: return
    AppUpdateDialog(
        info = info,
        phase = state.phase,
        onUpdate = viewModel::update,
        onDismiss = viewModel::dismiss,
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
        },
    )
}

@Composable
fun AppUpdateDialog(
    info: AppUpdateInfo,
    phase: UpdatePhase,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MiyaTheme.colors
    val busy = phase is UpdatePhase.Downloading || phase == UpdatePhase.Installing
    val canDismiss = !info.required && !busy

    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = canDismiss, dismissOnClickOutside = false),
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (info.required) "업데이트가 필요해요" else "새 버전이 나왔어요",
                color = colors.ink,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (info.versionName.isNotBlank()) {
                    Text(
                        text = "v${info.versionName}",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (info.notes.isNotBlank()) {
                    Text(
                        text = info.notes,
                        color = colors.ink,
                        fontSize = 14.sp,
                        modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                    )
                }
                when (phase) {
                    is UpdatePhase.Downloading -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { phase.progress },
                            color = colors.primary,
                            trackColor = colors.primary.copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "받는 중… ${(phase.progress * 100).toInt()}%",
                            color = colors.inkMuted,
                            fontSize = 12.sp,
                        )
                    }
                    UpdatePhase.Installing -> Text(
                        text = "설치 화면에서 \"업데이트\"를 눌러 주세요",
                        color = colors.inkMuted,
                        fontSize = 12.sp,
                    )
                    UpdatePhase.NeedsPermission -> Text(
                        text = "미야가 업데이트를 설치하려면 \"출처를 알 수 없는 앱 설치\"를 한 번 허용해야 해요. " +
                            "허용하고 돌아오면 이어서 받아요.",
                        color = colors.inkMuted,
                        fontSize = 12.sp,
                    )
                    is UpdatePhase.Failed -> Text(text = phase.message, color = colors.primary, fontSize = 12.sp)
                    UpdatePhase.Offer -> Unit
                }
            }
        },
        confirmButton = {
            Button(
                onClick = if (phase == UpdatePhase.NeedsPermission) onOpenSettings else onUpdate,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
            ) {
                Text(
                    when (phase) {
                        UpdatePhase.NeedsPermission -> "설정 열기"
                        is UpdatePhase.Failed -> "다시 시도"
                        else -> "업데이트"
                    },
                )
            }
        },
        dismissButton = if (canDismiss) {
            { TextButton(onClick = onDismiss) { Text("나중에", color = colors.inkMuted) } }
        } else {
            null
        },
    )
}

private val previewInfo = AppUpdateInfo(
    versionCode = 2,
    versionName = "1.1.0",
    apkUrl = "x",
    sha256 = "x",
    notes = "· 테마와 보이스팩이 나뉘었어요\n· 테마마다 글꼴을 고를 수 있어요",
)

@Preview(name = "업데이트 안내")
@Composable
private fun AppUpdateDialogPreview() {
    MiyaTheme { AppUpdateDialog(previewInfo, UpdatePhase.Offer, {}, {}, {}) }
}

@Preview(name = "업데이트 받는 중")
@Composable
private fun AppUpdateDialogDownloadingPreview() {
    MiyaTheme {
        AppUpdateDialog(previewInfo.copy(required = true), UpdatePhase.Downloading(0.42f), {}, {}, {})
    }
}
