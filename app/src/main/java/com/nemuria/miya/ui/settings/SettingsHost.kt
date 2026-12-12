package com.nemuria.miya.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.ui.components.rememberIsTwoPaneWindow
import com.nemuria.miya.ui.theme.MiyaTheme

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
    Terms,
}

/** 두 칸 배치에서 아직 아무것도 고르지 않았을 때 오른쪽에 여는 묶음. 목록의 맨 위다. */
private val DefaultPaneRoute = SettingsRoute.Account

/**
 * 두 칸 배치에서 뒤로가기가 설정 안에서 처리할 것이 있는지.
 *
 * 스택은 늘 `[Main, 묶음, (그 안의 하위 화면)]` 모양이다. 두 칸이면 Main과 묶음이
 * 함께 보이니 하위 화면이 열렸을 때만 하나 꺼낸다. 그 밖의 뒤로가기는 한 칸의
 * 설정 목록에서처럼 앱이 받는다(지금은 앱을 닫는다). 한 칸이면 Main 위에 뭐든
 * 있으면 꺼낸다.
 */
internal fun settingsBackEnabled(stackSize: Int, twoPane: Boolean): Boolean =
    if (twoPane) stackSize > 2 else stackSize > 1

/** 두 칸 배치의 오른쪽에 열어 둘 묶음. 스택이 Main뿐이면 맨 위 묶음을 연다. */
internal fun settingsPaneRoute(stack: List<SettingsRoute>): SettingsRoute =
    stack.getOrNull(1) ?: DefaultPaneRoute

/**
 * 설정 탭 전체.
 *
 * [MainActivity]의 화면 분기에 열한 개를 더하는 대신, 설정은 자기 안에서 스택을
 * 들고 뒤로가기를 처리한다. 바깥에서 보면 화면 하나다.
 *
 * 펼친 폴더블처럼 창이 넓으면 왼쪽에 설정 목록, 오른쪽에 고른 묶음을 함께 둔다.
 * 스택은 두 배치가 같이 쓴다. 그래서 펼친 채 "알람"을 열어 두고 접으면 한 칸
 * 알람 설정이 보이고, 거기서 뒤로가면 목록이 나온다. 접고 펴면 액티비티가 다시
 * 만들어지므로 스택은 rememberSaveable에 둔다.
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
    val stack = rememberSaveable(saver = SettingsStackSaver) {
        mutableStateListOf(SettingsRoute.Main)
    }
    val twoPane = rememberIsTwoPaneWindow()

    fun push(route: SettingsRoute) { stack.add(route) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    /** 목록에서 묶음을 고른다. 두 칸이면 옆 칸만 바꾸고 쌓지 않는다. */
    fun open(route: SettingsRoute) {
        if (twoPane) {
            stack.clear()
            stack.add(SettingsRoute.Main)
        }
        push(route)
    }

    BackHandler(enabled = settingsBackEnabled(stack.size, twoPane)) { pop() }

    // 치지직 로그인에서 돌아오면 결과를 보여 줄 계정 화면을 연다.
    LaunchedEffect(openAccount) {
        if (!openAccount) return@LaunchedEffect
        if (stack.last() != SettingsRoute.Account) open(SettingsRoute.Account)
        onAccountOpened()
    }

    if (!twoPane) {
        SettingsPage(
            route = stack.last(),
            viewModel = settingsViewModel,
            onOpen = ::open,
            onPush = ::push,
            // 묶음 첫 화면은 목록으로, 그 안의 하위 화면은 묶음으로 돌아간다.
            onBack = { pop() },
            onNavigateToThemes = onNavigateToThemes,
        )
        return
    }

    val paneRoute = settingsPaneRoute(stack)
    // 오른쪽 칸에 보일 화면. 묶음 안의 하위 화면(방해금지 시간, 라이선스 등)이
    // 열렸으면 그것이고, 아니면 묶음 첫 화면이다.
    val detailRoute = if (stack.size > 2) stack.last() else paneRoute

    Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.width(SettingsListPaneWidth).fillMaxHeight()) {
            SettingsScreen(onOpen = ::open, selected = paneRoute)
        }
        VerticalDivider(color = MiyaTheme.colors.surfaceMuted)
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            SettingsPage(
                route = detailRoute,
                viewModel = settingsViewModel,
                onOpen = ::open,
                onPush = ::push,
                // 묶음 첫 화면은 목록과 나란히 있으니 돌아갈 곳이 없다.
                onBack = if (detailRoute == paneRoute) null else ({ pop() }),
                onNavigateToThemes = onNavigateToThemes,
            )
        }
    }
}

/** 두 칸 배치의 왼쪽 목록 폭. 설정 설명 한 줄이 잘리지 않는 정도다. */
private val SettingsListPaneWidth = 380.dp

/**
 * 라우트 하나를 그린다.
 *
 * [onBack]은 묶음 첫 화면에서만 null일 수 있다. 하위 화면(방해금지 시간, 라이선스,
 * 문의, 개인정보)은 늘 자기 묶음으로 돌아가므로 null이면 꺼내기로 대신한다.
 */
@Composable
private fun SettingsPage(
    route: SettingsRoute,
    viewModel: SettingsViewModel,
    onOpen: (SettingsRoute) -> Unit,
    onPush: (SettingsRoute) -> Unit,
    onBack: (() -> Unit)?,
    onNavigateToThemes: () -> Unit,
) {
    val back: () -> Unit = onBack ?: {}
    when (route) {
        SettingsRoute.Main -> SettingsScreen(onOpen = onOpen)

        SettingsRoute.Account -> AccountSettingsScreen(
            viewModel = viewModel,
            onBack = onBack,
        )

        SettingsRoute.Alarm -> AlarmSettingsScreen(
            viewModel = viewModel,
            onBack = onBack,
        )

        SettingsRoute.Broadcast -> BroadcastSettingsScreen(
            viewModel = viewModel,
            onBack = onBack,
            onOpenDnd = { onPush(SettingsRoute.Dnd) },
        )

        SettingsRoute.Dnd -> DndSettingsScreen(
            viewModel = viewModel,
            onBack = back,
        )

        SettingsRoute.Permission -> PermissionSettingsScreen(onBack = onBack)

        SettingsRoute.Storage -> StorageSettingsScreen(
            viewModel = viewModel,
            onBack = onBack,
        )

        SettingsRoute.Display -> DisplaySettingsScreen(
            viewModel = viewModel,
            onBack = onBack,
            onNavigateToThemes = onNavigateToThemes,
        )

        SettingsRoute.Info -> InfoSettingsScreen(
            onBack = onBack,
            onOpen = onPush,
        )

        SettingsRoute.License -> LicenseScreen(onBack = back)

        SettingsRoute.Contact -> ContactScreen(onBack = back)

        SettingsRoute.Privacy -> com.nemuria.miya.ui.legal.LegalDocumentScreen(
            doc = com.nemuria.miya.ui.legal.LegalDoc.Privacy,
            onBack = back,
        )

        SettingsRoute.Terms -> com.nemuria.miya.ui.legal.LegalDocumentScreen(
            doc = com.nemuria.miya.ui.legal.LegalDoc.Terms,
            onBack = back,
        )
    }
}

/** 접고 펼 때 액티비티가 다시 만들어져도 열어 둔 설정 화면이 남게 이름으로 저장한다. */
private val SettingsStackSaver = listSaver<SnapshotStateList<SettingsRoute>, String>(
    save = { stack -> stack.map { it.name } },
    restore = { names ->
        mutableStateListOf<SettingsRoute>().apply {
            names.mapNotNullTo(this) { name -> SettingsRoute.entries.find { it.name == name } }
            if (isEmpty() || first() != SettingsRoute.Main) add(0, SettingsRoute.Main)
        }
    },
)
