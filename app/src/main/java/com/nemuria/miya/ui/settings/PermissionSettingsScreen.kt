package com.nemuria.miya.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import com.nemuria.miya.ui.permission.readAlarmPermissionState
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 권한 상태 보기.
 *
 * 권한이 하나라도 없으면 `AlarmPermissionGate`가 앱을 덮으므로, 이 화면은 강제하지
 * 않고 지금 상태만 보여준다. 게이트가 다루지 않는 배터리 최적화는 여기가 유일한
 * 진입점이다 — 정확한 알람 권한이 있어도 제조사 절전이 서비스를 죽이면 알람은 안 울린다.
 */
@Composable
fun PermissionSettingsScreen(onBack: (() -> Unit)?) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current

    var state by remember { mutableStateOf(readAlarmPermissionState(context)) }
    var batteryExempt by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    // 시스템 설정에 갔다 돌아오면 값이 바뀌어 있다. 돌아올 때마다 다시 읽는다.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state = readAlarmPermissionState(context)
                batteryExempt = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        MiyaTopBar(title = "권한", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(
            title = "알림",
            description = "알람 표시 권한을 설정합니다.",
            value = grantedLabel(state.notification),
            showArrow = true,
            onClick = { context.openAppNotificationSettings() },
        )

        SettingsRow(
            title = "정확한 알람",
            description = "정확한 알람 권한을 설정합니다.",
            value = grantedLabel(state.exactAlarm),
            showArrow = true,
            onClick = { context.openExactAlarmSettings() },
        )

        SettingsRow(
            title = "전체 화면 알림",
            description = "전체 화면 알림 권한을 설정합니다.",
            value = grantedLabel(state.fullScreenIntent),
            showArrow = true,
            onClick = { context.openFullScreenIntentSettings() },
        )

        SettingsRow(
            title = "배터리 최적화",
            description = "목록에서 미야를 찾아 배터리 최적화를 꺼 주세요. 예외가 아니면 알람이 늦거나 울리지 않을 수 있습니다.",
            value = grantedLabel(batteryExempt),
            showArrow = true,
            onClick = { context.openBatteryOptimizationSettings() },
        )

        Spacer(Modifier.height(120.dp))
    }
}

private fun grantedLabel(granted: Boolean) = if (granted) "허용" else "허용 안 함"

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun Context.openAppNotificationSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    } else {
        appDetailsIntent()
    }
    startActivitySafely(intent)
}

private fun Context.openExactAlarmSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
    } else {
        appDetailsIntent()
    }
    startActivitySafely(intent)
}

private fun Context.openFullScreenIntentSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Intent(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Uri.parse("package:$packageName"),
        )
    } else {
        appDetailsIntent()
    }
    startActivitySafely(intent)
}

/**
 * 배터리 최적화 목록을 연다. 유저가 목록에서 미야를 찾아 끈다.
 *
 * 아래 두 가지를 시도했고 둘 다 접었다. 다시 시도하지 않도록 남긴다.
 *
 * **목록을 우리 앱 위치로 스크롤·강조하는 것은 불가능하다.** 설정 앱의 하이라이트
 * 인자(`Settings.EXTRA_FRAGMENT_ARG_KEY`, `":settings:fragment_args_key"`)를 실어
 * 보내도 안드로이드 16에서 아무 일도 일어나지 않는다. 앱별 배터리 화면을 직접 여는
 * `android.settings.APP_BATTERY_SETTINGS`는 아예 해석되지 않는다.
 *
 * **앱 정보 화면(`ACTION_APPLICATION_DETAILS_SETTINGS`)으로 보내는 쪽도 아니다.**
 * 우리 앱 페이지가 바로 열려서 좋아 보이지만, 배터리와 무관한 줄이 일곱 개고
 * 삭제·강제 중지가 맨 위에 있어 무엇을 하러 왔는지가 흐려진다. 화면 전체가 배터리
 * 얘기인 목록 쪽이 덜 헷갈린다.
 *
 * 한 번에 끝내는 길은 시스템 다이얼로그(`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)
 * 뿐인데, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` 권한 선언과 스토어 용도 소명이 따른다.
 */
private fun Context.openBatteryOptimizationSettings() {
    startActivitySafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
}

private fun Context.appDetailsIntent() =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))

/** 기기에 해당 설정 화면이 없을 수 있다. 없으면 앱 상세 화면으로 물러난다. */
private fun Context.startActivitySafely(intent: Intent) {
    val withFlag = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(withFlag) }.onFailure {
        runCatching { startActivity(appDetailsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

// =================================================================
// 프리뷰
//
// 실제 권한 상태는 기기에서 읽으므로, 프리뷰는 레이아웃 확인용이다.
// =================================================================

@Preview(showBackground = true, name = "권한 설정", heightDp = 640)
@Composable
private fun PermissionSettingsScreenPreview() {
    MiyaTheme { PermissionSettingsScreen(onBack = {}) }
}
