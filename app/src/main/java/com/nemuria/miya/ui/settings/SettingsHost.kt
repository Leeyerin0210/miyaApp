package com.nemuria.miya.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel

/** 설정 안의 화면들. 하나의 탭 안에서만 오가므로 앱 전역 라우트로 올리지 않는다. */
enum class SettingsRoute {
    Main,
    Account,
    Alarm,
    Broadcast,
    Dnd,
    Permission,
    Storage,
    Display,
    Info,
    License,
    Contact,
    Privacy,
}

/**
 * 설정 탭 전체.
 *
 * [MainActivity]의 화면 분기에 열한 개를 더하는 대신, 설정은 자기 안에서 스택을
 * 들고 뒤로가기를 처리한다. 바깥에서 보면 화면 하나다.
 *
 * 뷰모델은 여기서 한 번 만들어 하위 화면에 내려준다. 화면마다 `hiltViewModel()`을
 * 부르면 설정 안을 오갈 때마다 구독이 끊겼다 붙어 값이 깜빡인다.
 */
@Composable
fun SettingsHost(
    onNavigateToThemes: () -> Unit,
    openAccount: Boolean = false,
    onAccountOpened: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val stack = remember { mutableStateListOf(SettingsRoute.Main) }
    fun push(route: SettingsRoute) { stack.add(route) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) { pop() }

    // 치지직 로그인에서 돌아오면 결과를 보여 줄 계정 화면을 연다.
    LaunchedEffect(openAccount) {
        if (!openAccount) return@LaunchedEffect
        if (stack.last() != SettingsRoute.Account) push(SettingsRoute.Account)
        onAccountOpened()
    }

    when (stack.last()) {
        SettingsRoute.Main -> SettingsScreen(onOpen = { push(it) })

        SettingsRoute.Account -> AccountSettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
        )

        SettingsRoute.Alarm -> AlarmSettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
        )

        SettingsRoute.Broadcast -> BroadcastSettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
            onOpenDnd = { push(SettingsRoute.Dnd) },
        )

        SettingsRoute.Dnd -> DndSettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
        )

        SettingsRoute.Permission -> PermissionSettingsScreen(onBack = { pop() })

        SettingsRoute.Storage -> StorageSettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
        )

        SettingsRoute.Display -> DisplaySettingsScreen(
            viewModel = settingsViewModel,
            onBack = { pop() },
            onNavigateToThemes = onNavigateToThemes,
        )

        SettingsRoute.Info -> InfoSettingsScreen(
            onBack = { pop() },
            onOpen = { push(it) },
        )

        SettingsRoute.License -> LicenseScreen(onBack = { pop() })

        SettingsRoute.Contact -> ContactScreen(onBack = { pop() })

        SettingsRoute.Privacy -> PrivacyInfoScreen(onBack = { pop() })
    }
}
