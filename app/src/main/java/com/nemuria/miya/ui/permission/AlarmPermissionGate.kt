package com.nemuria.miya.ui.permission

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 알람 권한이 모두 허용될 때까지 앱 본체를 덮는 전체화면 게이트.
 *
 * 안내가 아니라 차단이다. "나중에"가 없다 — 알람 앱이 정확한 알람 권한 없이
 * 도는 것은 핵심 약속을 못 지키는 상태이기 때문이다.
 *
 * 유저가 시스템 설정에 다녀오면 ON_RESUME에서 권한을 다시 읽는다. 셋이 모두
 * 허용되면 [onAllGranted]가 호출되어 게이트가 사라진다.
 */
@Composable
fun AlarmPermissionGate(onAllGranted: () -> Unit) {
    val context = LocalContext.current
    val colors = MiyaTheme.colors
    var state by remember { mutableStateOf(readAlarmPermissionState(context)) }

    fun refresh() {
        val next = readAlarmPermissionState(context)
        state = next
        if (next.allGranted) onAllGranted()
    }

    // 설정 화면에서 돌아오면 다시 확인한다.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "알람이 제때 울리려면\n세 가지가 필요합니다",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                lineHeight = 30.sp,
            )
            Text(
                text = "하나라도 빠지면 알람이 울리지 않거나 잠금화면에 뜨지 않습니다.",
                fontSize = 13.sp,
                color = colors.ink.copy(alpha = 0.7f),
                lineHeight = 18.sp,
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionRow(
                    icon = Icons.Default.Notifications,
                    title = "알림 표시",
                    description = "알람이 울릴 때 화면에 알림을 띄웁니다",
                    granted = state.notification,
                    onGrant = {
                        notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionRow(
                    icon = Icons.Default.Alarm,
                    title = "정확한 알람",
                    description = "지정한 시각에 정확히 울립니다",
                    granted = state.exactAlarm,
                    onGrant = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                PermissionRow(
                    icon = Icons.Default.OpenInNew,
                    title = "잠금화면 위 전체화면",
                    description = "화면이 잠겨 있어도 알람 화면을 띄웁니다",
                    granted = state.fullScreenIntent,
                    onGrant = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:${context.packageName}"),
                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = colors.inkMuted.copy(alpha = 0.2f))

            // 권한을 영구 거부하면 런타임 요청이 무반응으로 끝난다.
            // 이 링크가 없으면 유저가 게이트에 갇혀 앱을 영영 쓸 수 없다.
            Text(
                text = "버튼을 눌러도 반응이 없다면 → 앱 설정 열기",
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    }
                    .padding(vertical = 10.dp),
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceMuted)
            .padding(14.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.Check else icon,
            contentDescription = null,
            tint = if (granted) colors.primary else colors.inkMuted,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.ink)
            Text(description, fontSize = 12.sp, color = colors.ink.copy(alpha = 0.65f))
        }
        if (granted) {
            Text("허용됨", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
        } else {
            Surface(
                color = colors.primary,
                shape = RoundedCornerShape(50),
                modifier = Modifier.clickable { onGrant() },
            ) {
                Text(
                    text = "허용하기",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary,
                )
            }
        }
    }
}

// =================================================================
// 프리뷰
//
// 실제 권한 상태는 기기에서 읽으므로 게이트 자체는 레이아웃만 본다.
// =================================================================

@Preview(showBackground = true, name = "권한 줄")
@Composable
private fun PermissionRowPreview() {
    MiyaTheme {
        Column {
            PermissionRow(
                icon = Icons.Default.Notifications,
                title = "알림 권한",
                description = "알람이 울릴 때 화면에 띄우려면 필요해요",
                granted = false,
                onGrant = {},
            )
            PermissionRow(
                icon = Icons.Default.Notifications,
                title = "정확한 알람",
                description = "정해진 시각에 정확히 울리려면 필요해요",
                granted = true,
                onGrant = {},
            )
        }
    }
}
