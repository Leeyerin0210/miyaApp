package com.nemuria.miya.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.R
import com.nemuria.miya.ui.components.MiyaTextField
import com.nemuria.miya.ui.components.SoftCard
import com.nemuria.miya.ui.theme.MiyaTheme

enum class EmailAuthMode { LOGIN, SIGN_UP, RESET_PASSWORD }

@Composable
fun EmailAuthScreen(
    viewModel: EmailAuthViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState) {
        if (uiState is EmailAuthState.Success) {
            onLoginSuccess()
        }
    }

    EmailAuthContent(
        uiState = uiState,
        onBack = onBack,
        onSignIn = { email, password -> viewModel.signIn(email, password) },
        onSignUp = { email, password -> viewModel.signUp(email, password) },
        onSendPasswordReset = { email -> viewModel.sendPasswordReset(email) },
        onModeChanged = { viewModel.resetState() },
    )
}

@Composable
fun EmailAuthContent(
    uiState: EmailAuthState,
    onBack: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit,
    onSendPasswordReset: (String) -> Unit,
    onModeChanged: () -> Unit,
) {
    var mode by remember { mutableStateOf(EmailAuthMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = MiyaTheme.colors

    fun switchMode(newMode: EmailAuthMode) {
        mode = newMode
        onModeChanged()
    }

    LaunchedEffect(uiState) {
        if (uiState is EmailAuthState.Error) {
            snackbarHostState.showSnackbar(uiState.message)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to colors.primary.copy(alpha = 0.14f),
                        0.4f to colors.background,
                        1f to colors.background,
                    ),
                ),
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surface,
                    shadowElevation = 1.dp,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "뒤로",
                        tint = colors.ink,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onBack,
                            )
                            .padding(10.dp)
                            .size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(text = "✦", color = colors.secondary, fontSize = 18.sp)
                    Text(
                        text = when (mode) {
                            EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_title)
                            EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_title)
                            EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_title)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                SoftCard(modifier = Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                    MiyaTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = stringResource(id = R.string.email_hint),
                        keyboardType = KeyboardType.Email,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (mode != EmailAuthMode.RESET_PASSWORD) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MiyaTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(id = R.string.password_hint),
                            isPassword = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (uiState is EmailAuthState.PasswordResetSent && mode == EmailAuthMode.RESET_PASSWORD) {
                        Text(
                            text = stringResource(id = R.string.email_auth_reset_sent),
                            color = colors.primary,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (uiState is EmailAuthState.Loading) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    } else {
                        val canSubmit = email.isNotBlank() &&
                            (mode == EmailAuthMode.RESET_PASSWORD || password.isNotBlank())
                        Button(
                            onClick = {
                                when (mode) {
                                    EmailAuthMode.LOGIN -> onSignIn(email, password)
                                    EmailAuthMode.SIGN_UP -> onSignUp(email, password)
                                    EmailAuthMode.RESET_PASSWORD -> onSendPasswordReset(email)
                                }
                            },
                            enabled = canSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                        ) {
                            Text(
                                text = when (mode) {
                                    EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_button)
                                    EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_button)
                                    EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_button)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                when (mode) {
                    EmailAuthMode.LOGIN -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_forgot_password),
                            color = colors.ink.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.RESET_PASSWORD) },
                                )
                                .padding(vertical = 6.dp),
                        )
                        Text(
                            text = stringResource(id = R.string.email_auth_go_to_signup),
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.SIGN_UP) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }

                    EmailAuthMode.SIGN_UP -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_go_to_login),
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.LOGIN) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }

                    EmailAuthMode.RESET_PASSWORD -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_back_to_login),
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { switchMode(EmailAuthMode.LOGIN) },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun EmailAuthScreenPreview() {
    MiyaTheme {
        EmailAuthContent(
            uiState = EmailAuthState.Idle,
            onBack = {},
            onSignIn = { _, _ -> },
            onSignUp = { _, _ -> },
            onSendPasswordReset = {},
            onModeChanged = {},
        )
    }
}

@Preview(showBackground = true, name = "이메일 — 진행 중")
@Composable
private fun EmailAuthLoadingPreview() {
    MiyaTheme {
        EmailAuthContent(
            uiState = EmailAuthState.Loading,
            onBack = {},
            onSignIn = { _, _ -> },
            onSignUp = { _, _ -> },
            onSendPasswordReset = {},
            onModeChanged = {},
        )
    }
}

@Preview(showBackground = true, name = "이메일 — 오류")
@Composable
private fun EmailAuthErrorPreview() {
    MiyaTheme {
        EmailAuthContent(
            uiState = EmailAuthState.Error("비밀번호가 올바르지 않습니다."),
            onBack = {},
            onSignIn = { _, _ -> },
            onSignUp = { _, _ -> },
            onSendPasswordReset = {},
            onModeChanged = {},
        )
    }
}

@Preview(showBackground = true, name = "이메일 — 재설정 메일 보냄")
@Composable
private fun EmailAuthResetSentPreview() {
    MiyaTheme {
        EmailAuthContent(
            uiState = EmailAuthState.PasswordResetSent,
            onBack = {},
            onSignIn = { _, _ -> },
            onSignUp = { _, _ -> },
            onSendPasswordReset = {},
            onModeChanged = {},
        )
    }
}
