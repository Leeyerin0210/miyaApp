package com.nemuria.miya.ui.shop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nemuria.miya.domain.model.LockState
import com.nemuria.miya.ui.theme.MiyaTheme

/** 잠긴 테마·보이스팩 중 시트가 보여 줄 것. 테마와 보이스팩이 같은 시트를 쓴다. */
data class LockedItem(val name: String, val minSubMonth: Int)

/** 갤러리 카드와 알람 편집의 자물쇠 옆에 붙는 문구. */
fun lockBadgeText(minSubMonth: Int): String = "구독 ${minSubMonth}개월부터"

/**
 * 잠긴 테마를 눌렀을 때 뜨는 시트. 왜 잠겼는지([LockState])에 따라 할 일을 하나 보여 준다.
 *
 * 시트가 떠 있는 동안 로그인하거나 "지금 확인"으로 구독이 확인되면 [state]가 [LockState.Open]으로
 * 바뀌고, 이제 쓸 수 있다고 알린다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedThemeSheet(
    item: LockedItem,
    state: LockState,
    loginAvailable: Boolean,
    refreshing: Boolean,
    /** "지금 확인"의 결과 안내. 없으면 null. */
    message: String?,
    onLogin: () -> Unit,
    onOpenChannel: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
        scrimColor = colors.ink.copy(alpha = 0.32f),
    ) {
        LockedThemeSheetContent(
            item = item,
            state = state,
            loginAvailable = loginAvailable,
            refreshing = refreshing,
            message = message,
            onLogin = onLogin,
            onOpenChannel = onOpenChannel,
            onRefresh = onRefresh,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun LockedThemeSheetContent(
    item: LockedItem,
    state: LockState,
    loginAvailable: Boolean,
    refreshing: Boolean,
    message: String?,
    onLogin: () -> Unit,
    onOpenChannel: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state != LockState.Open) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
            }
            Text(text = item.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.ink)
        }

        when (state) {
            LockState.NeedLogin -> {
                Body(lockBadgeText(item.minSubMonth) + " 쓸 수 있어요")
                PrimaryButton(
                    text = if (loginAvailable) "치지직으로 로그인하고 구독 확인하기" else "로그인은 준비 중이에요",
                    enabled = loginAvailable,
                    onClick = onLogin,
                )
            }
            LockState.NeedSubscription -> {
                Body("미야를 구독하면 열려요")
                PrimaryButton(text = "치지직 채널 열기", onClick = onOpenChannel)
                RefreshRow(refreshing = refreshing, onRefresh = onRefresh)
            }
            is LockState.NeedMonths -> {
                Body("구독 ${state.required}개월부터 열려요 (지금 ${state.current}개월째)")
                RefreshRow(refreshing = refreshing, onRefresh = onRefresh)
            }
            LockState.Open -> {
                Body("이제 쓸 수 있어요")
                PrimaryButton(text = "닫기", onClick = onDismiss)
            }
        }

        if (message != null) {
            Text(text = message, fontSize = 13.sp, color = colors.primary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        color = MiyaTheme.colors.inkMuted,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MiyaTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.surfaceMuted,
            disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        Text(text = text, fontWeight = FontWeight.Bold)
    }
}

/** "구독했는데 안 열려요 → 지금 확인". 확인하는 동안에는 다시 누르지 못한다. */
@Composable
private fun RefreshRow(refreshing: Boolean, onRefresh: () -> Unit) {
    val colors = MiyaTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = "구독했는데 안 열려요", fontSize = 13.sp, color = colors.inkMuted)
        TextButton(onClick = onRefresh, enabled = !refreshing) {
            if (refreshing) {
                CircularProgressIndicator(color = colors.primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Text(text = "지금 확인", color = colors.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// =================================================================
// 프리뷰 — 시트 창은 프리뷰에 안 뜨므로 내용만 본다.
// =================================================================

private val previewItem = LockedItem(name = "겨울 스킨", minSubMonth = 3)

@Preview(showBackground = true, name = "잠김 — 로그인 안 함")
@Composable
private fun LockedNeedLoginPreview() {
    MiyaTheme {
        LockedThemeSheetContent(previewItem, LockState.NeedLogin, true, false, null, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, name = "잠김 — 구독 아님")
@Composable
private fun LockedNeedSubscriptionPreview() {
    MiyaTheme {
        LockedThemeSheetContent(
            previewItem,
            LockState.NeedSubscription,
            true,
            false,
            "확인했지만 아직 열리지 않았어요",
            {}, {}, {}, {},
        )
    }
}

@Preview(showBackground = true, name = "잠김 — 개월수 부족")
@Composable
private fun LockedNeedMonthsPreview() {
    MiyaTheme {
        LockedThemeSheetContent(previewItem, LockState.NeedMonths(3, 1), true, true, null, {}, {}, {}, {})
    }
}
