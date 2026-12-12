package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

private data class SettingsEntry(
    val route: SettingsRoute,
    val title: String,
    val description: String,
    val icon: ImageVector,
)

private val Entries = listOf(
    SettingsEntry(
        SettingsRoute.Account,
        "계정",
        "치지직 로그인, 구독 확인, 내 기록 지우기",
        Icons.Outlined.AccountCircle,
    ),
    SettingsEntry(
        SettingsRoute.Alarm,
        "알람",
        "스누즈, 볼륨, 진동, 자동 종료, 기본 목소리",
        Icons.Outlined.Alarm,
    ),
    SettingsEntry(
        SettingsRoute.Broadcast,
        "방송 알림",
        "알림 켬/끔, 알림 목소리, 방해금지 시간",
        Icons.Outlined.Campaign,
    ),
    SettingsEntry(
        SettingsRoute.Permission,
        "권한",
        "알림, 정확한 알람, 전체 화면 알림, 배터리 최적화",
        Icons.Default.Shield,
    ),
    SettingsEntry(
        SettingsRoute.Storage,
        "저장 공간",
        "목소리·영상 용량, 보관 한도, 삭제",
        Icons.Default.Storage,
    ),
    SettingsEntry(
        SettingsRoute.Display,
        "화면",
        "다크모드, 테마",
        Icons.Default.Palette,
    ),
    SettingsEntry(
        SettingsRoute.Info,
        "정보",
        "버전, 약관, 개인정보 처리방침, 문의하기",
        Icons.Outlined.Info,
    ),
)

/**
 * 설정 첫 화면. 묶음으로 들어가는 문 일곱 개만 둔다.
 *
 * [selected]가 있으면 두 칸 배치의 왼쪽 칸이다. 오른쪽에 열린 묶음을 칠해 두고,
 * 눌러도 옆 칸이 바뀔 뿐 넘어가지 않으니 화살표는 그리지 않는다.
 */
@Composable
fun SettingsScreen(
    onOpen: (SettingsRoute) -> Unit,
    selected: SettingsRoute? = null,
) {
    val colors = MiyaTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        item {
            MiyaTopBar(title = "설정", modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(TopBarGap))
        }

        items(Entries.size) { index ->
            val entry = Entries[index]
            SettingsRow(
                title = entry.title,
                description = entry.description,
                icon = entry.icon,
                showArrow = selected == null,
                onClick = { onOpen(entry.route) },
                modifier = if (entry.route == selected) {
                    Modifier.background(colors.primary.copy(alpha = 0.12f))
                } else {
                    Modifier
                },
            )
        }

        // 하단 탭에 마지막 줄이 가리지 않게 띄운다.
        item { Spacer(Modifier.height(120.dp)) }
    }
}

// =================================================================
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "설정 목록", heightDp = 640)
@Composable
private fun SettingsScreenPreview() {
    MiyaTheme { SettingsScreen(onOpen = {}) }
}

@Preview(showBackground = true, name = "설정 목록 — 두 칸 왼쪽", widthDp = 360, heightDp = 640)
@Composable
private fun SettingsScreenSelectedPreview() {
    MiyaTheme { SettingsScreen(onOpen = {}, selected = SettingsRoute.Alarm) }
}
