package com.nemuria.miya.ui.shop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.tooling.preview.Preview
import com.nemuria.miya.ui.theme.MiyaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeRedeemDialog(
    codeInput: String,
    error: String?,
    redeeming: Boolean,
    successThemeName: String?,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MiyaTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("코드 입력", style = MaterialTheme.typography.titleLarge, color = colors.ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                if (successThemeName != null) {
                    Text("'$successThemeName' 테마가 개방되었습니다!", color = colors.primary)
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = colors.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Box(Modifier.fillMaxSize().clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                            Text("확인", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = onInputChange,
                        singleLine = true,
                        placeholder = { Text("코드를 입력하세요", color = colors.ink.copy(alpha = 0.4f)) },
                        isError = error != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        color = colors.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Box(
                            Modifier.fillMaxSize().clickable(enabled = !redeeming) { onSubmit() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (redeeming) {
                                CircularProgressIndicator(color = colors.onPrimary, strokeWidth = 2.dp, modifier = Modifier.height(20.dp))
                            } else {
                                Text("개방하기", color = colors.onPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =================================================================
// 프리뷰
// =================================================================

@Preview(showBackground = true, name = "코드 입력")
@Composable
private fun CodeRedeemDialogPreview() {
    MiyaTheme {
        CodeRedeemDialog(
            codeInput = "MIYA2026",
            error = null,
            redeeming = false,
            successThemeName = null,
            onInputChange = {},
            onSubmit = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, name = "코드 — 오류")
@Composable
private fun CodeRedeemDialogErrorPreview() {
    MiyaTheme {
        CodeRedeemDialog(
            codeInput = "WRONG",
            error = "코드를 찾을 수 없습니다.",
            redeeming = false,
            successThemeName = null,
            onInputChange = {},
            onSubmit = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, name = "코드 — 성공")
@Composable
private fun CodeRedeemDialogSuccessPreview() {
    MiyaTheme {
        CodeRedeemDialog(
            codeInput = "MIYA2026",
            error = null,
            redeeming = false,
            successThemeName = "테스트 테마",
            onInputChange = {},
            onSubmit = {},
            onDismiss = {},
        )
    }
}
