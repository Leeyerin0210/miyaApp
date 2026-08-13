package com.nemuria.miya.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.components.MiyaTopBar
import com.nemuria.miya.ui.components.TopBarGap
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

private data class OssLibrary(val name: String, val license: String)

/**
 * 앱이 싣고 있는 오픈소스 목록.
 *
 * 자동 생성 플러그인(oss-licenses)을 붙이면 전문까지 보여줄 수 있지만, 빌드 구성을
 * 건드리는 일이라 지금은 직접 적는다. 의존성을 더하면 이 목록도 같이 손봐야 한다.
 */
private val Libraries = listOf(
    OssLibrary("AndroidX / Jetpack Compose", "Apache License 2.0"),
    OssLibrary("Kotlin / kotlinx.coroutines", "Apache License 2.0"),
    OssLibrary("Material Components for Android", "Apache License 2.0"),
    OssLibrary("Dagger Hilt", "Apache License 2.0"),
    OssLibrary("Room", "Apache License 2.0"),
    OssLibrary("Coil", "Apache License 2.0"),
    OssLibrary("Firebase Android SDK", "Apache License 2.0"),
    OssLibrary("RootBeer", "Apache License 2.0"),
    OssLibrary("Calendar Compose", "Apache License 2.0"),
)

@Composable
fun LicenseScreen(onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        item {
            MiyaTopBar(title = "오픈소스 라이선스", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(TopBarGap))
            Text(
                text = "이 앱은 다음 오픈소스 소프트웨어를 포함하고 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        items(Libraries.size) { index ->
            val library = Libraries[index]
            SettingsRow(title = library.name, description = library.license)
        }

        item {
            Text(
                text = "전체 라이선스 텍스트는 각 프로젝트의 저장소에서 확인할 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
fun ContactScreen(onBack: () -> Unit) {
    val colors = MiyaTheme.colors
    val context = LocalContext.current
    var notReady by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        MiyaTopBar(title = "문의하기", onBack = onBack, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(TopBarGap))

        SettingsRow(
            icon = Icons.Default.MailOutline,
            title = "이메일 보내기",
            description = SettingsLinks.SUPPORT_EMAIL.ifBlank { "준비 중" },
            showArrow = true,
            onClick = {
                val opened = context.openMail(SettingsLinks.SUPPORT_EMAIL, "미야 앱 문의")
                if (!opened) notReady = true
            },
        )

        SettingsRow(
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            title = "자주 묻는 질문",
            description = "FAQ 바로가기",
            showArrow = true,
            onClick = { if (!context.openLink(SettingsLinks.FAQ)) notReady = true },
        )

        SettingsRow(
            icon = Icons.AutoMirrored.Filled.Chat,
            title = "1:1 문의하기",
            description = "문의 내용을 작성해 주세요.",
            showArrow = true,
            onClick = { if (!context.openLink(SettingsLinks.INQUIRY)) notReady = true },
        )

        Spacer(Modifier.height(120.dp))
    }

    if (notReady) {
        NotReadyDialog(onDismiss = { notReady = false })
    }
}


// =================================================================
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "오픈소스 라이선스", heightDp = 640)
@Composable
private fun LicenseScreenPreview() {
    MiyaTheme { LicenseScreen(onBack = {}) }
}

@Preview(showBackground = true, name = "문의", heightDp = 640)
@Composable
private fun ContactScreenPreview() {
    MiyaTheme { ContactScreen(onBack = {}) }
}
