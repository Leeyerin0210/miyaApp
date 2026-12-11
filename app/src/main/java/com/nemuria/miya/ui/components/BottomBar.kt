package com.nemuria.miya.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 하단 탭의 높이. 시스템 내비게이션 바 높이는 빠져 있다. 탭 아래로 콘텐츠를 띄우는 화면은
 * `navigationBarsPadding()`과 이 값을 함께 써야 3버튼 내비게이션이나 작업 표시줄에서도 가리지 않는다.
 */
val BottomNavBarHeight = 64.dp

private data class NavTab(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

private val navTabs = listOf(
    NavTab("home", "홈", Icons.Default.Home),
    NavTab("alarm", "알람", Icons.Default.MusicNote),
    NavTab("gallery", "테마", Icons.Default.Palette),
    NavTab("schedule", "스케줄", Icons.Default.CalendarMonth),
    // 탭 라벨과 화면 제목은 같은 낱말을 쓴다. 이 탭은 설정만 담는다.
    NavTab("profile", "설정", Icons.Default.Settings),
)

@Composable
fun MiyaBottomNavigationBar(
    currentScreen: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors

    Surface(
        color = colors.surface,
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(BottomNavBarHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            navTabs.forEach { tab ->
                MiyaBottomNavItem(
                    tab = tab,
                    isSelected = currentScreen == tab.key,
                    onClick = { onNavigate(tab.key) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MiyaBottomNavItem(
    tab: NavTab,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiyaTheme.colors
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colors.primary else colors.inkMuted,
        label = "navColor",
    )

    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MiyaBottomNavigationBarPreview() {
    MiyaTheme {
        MiyaBottomNavigationBar(
            currentScreen = "home",
            onNavigate = {},
        )
    }
}

@Preview(showBackground = true, name = "바텀바 — 탭별")
@Composable
private fun MiyaBottomNavigationBarTabsPreview() {
    MiyaTheme {
        Column {
            MiyaBottomNavigationBar(currentScreen = "alarm", onNavigate = {})
            MiyaBottomNavigationBar(currentScreen = "schedule", onNavigate = {})
        }
    }
}

@Preview(showBackground = true, name = "바텀바 한 칸")
@Composable
private fun MiyaBottomNavItemPreview() {
    MiyaTheme {
        Row(modifier = Modifier.padding(12.dp)) {
            MiyaBottomNavItem(
                tab = NavTab(key = "home", label = "홈", icon = Icons.Default.Home),
                isSelected = true,
                onClick = {},
            )
            MiyaBottomNavItem(
                tab = NavTab(key = "alarm", label = "알람", icon = Icons.Default.MusicNote),
                isSelected = false,
                onClick = {},
            )
        }
    }
}
