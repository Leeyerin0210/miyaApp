package com.nemuria.miya.ui.legal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nemuria.miya.ui.theme.MiyaTheme

/**
 * 첫 실행 동의 판. 약관을 크게 바꿔 다시 동의를 받아야 하면 이 값을 올린다 —
 * 저장된 값과 다르면 첫 실행 화면이 다시 뜬다.
 */
const val START_CONSENT_VERSION = "2026-12-14"
const val START_CONSENT_KEY = "start_consent_version"

/** 저장된 동의 판으로 첫 실행 화면을 건너뛸지 정한다. */
fun startConsentGiven(saved: String?): Boolean = saved == START_CONSENT_VERSION

/** 첫 실행 화면의 체크 상태. 둘 다 필수다. */
data class StartConsent(val terms: Boolean = false, val age: Boolean = false) {
    val canStart: Boolean get() = terms && age
}

/**
 * 처음 켜면 앱 전체를 덮는 동의 화면.
 *
 * 이용약관 동의와 만 14세 이상 확인을 받는다(이용약관 제5조, 처리방침 4절). 만 14세 미만은
 * 앱을 쓰지 않는다 — 로그인만 막는 방식보다 단순하고, 약관 동의도 체크로 분명히 남는다
 * (2026-12-12 결정). 처리방침은 동의받을 대상이 아니라 공개하는 문서라서 링크만 둔다.
 *
 * 뒤로가기는 앱을 닫는다. 동의하지 않고 들어갈 길은 없다.
 */
@Composable
fun StartConsentGate(onStart: () -> Unit, onExit: () -> Unit) {
    val colors = MiyaTheme.colors
    var consent by rememberSaveable(stateSaver = StartConsentSaver) { mutableStateOf(StartConsent()) }
    var openDoc by rememberSaveable { mutableStateOf<LegalDoc?>(null) }

    BackHandler(onBack = onExit)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            // 빈 곳을 눌러도 밑의 홈 화면으로 터치가 새지 않게 받아 둔다.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Column(Modifier.widthIn(max = 420.dp)) {
            Text(
                "미야와 함께하기 전에",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "아래 두 가지를 확인해 주세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted,
            )
            Spacer(Modifier.height(24.dp))

            ConsentRow(
                text = "이용약관에 동의합니다 (필수)",
                checked = consent.terms,
                onToggle = { consent = consent.copy(terms = it) },
                onView = { openDoc = LegalDoc.Terms },
            )
            ConsentRow(
                text = "만 14세 이상입니다 (필수)",
                checked = consent.age,
                onToggle = { consent = consent.copy(age = it) },
            )

            TextButton(onClick = { openDoc = LegalDoc.Privacy }) {
                Text("개인정보 처리방침 보기", color = colors.inkMuted, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onStart,
                enabled = consent.canStart,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("시작하기", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "만 14세 미만은 미야 앱을 이용할 수 없어요.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

    openDoc?.let { doc -> LegalDocumentDialog(doc = doc, onDismiss = { openDoc = null }) }
}

@Composable
private fun ConsentRow(
    text: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    onView: (() -> Unit)? = null,
) {
    val colors = MiyaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle)
                .padding(vertical = 4.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(checkedColor = colors.primary, uncheckedColor = colors.inkMuted),
                modifier = Modifier.padding(12.dp),
            )
            Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        }
        if (onView != null) {
            TextButton(onClick = onView) { Text("보기", color = colors.primary) }
        }
    }
}

private val StartConsentSaver = androidx.compose.runtime.saveable.listSaver<StartConsent, Boolean>(
    save = { listOf(it.terms, it.age) },
    restore = { StartConsent(it[0], it[1]) },
)

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun StartConsentGatePreview() {
    MiyaTheme { StartConsentGate(onStart = {}, onExit = {}) }
}
