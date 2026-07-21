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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.R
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

    fun switchMode(newMode: EmailAuthMode) {
        mode = newMode
        onModeChanged()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiyaTheme.colors.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "뒤로",
                    tint = MiyaTheme.colors.onSurfaceA,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack,
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = when (mode) {
                        EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_title)
                        EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_title)
                        EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_title)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MiyaTheme.colors.onSurfaceA,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(modifier = Modifier.height(32.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(id = R.string.email_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                if (mode != EmailAuthMode.RESET_PASSWORD) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(id = R.string.password_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (uiState is EmailAuthState.PasswordResetSent && mode == EmailAuthMode.RESET_PASSWORD) {
                    Text(
                        text = stringResource(id = R.string.email_auth_reset_sent),
                        color = MiyaTheme.colors.primary,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                } else if (uiState is EmailAuthState.Loading) {
                    CircularProgressIndicator(
                        color = MiyaTheme.colors.primary,
                        modifier = Modifier.size(40.dp),
                    )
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
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MiyaTheme.colors.primary,
                            contentColor = MiyaTheme.colors.background,
                        ),
                    ) {
                        Text(
                            text = when (mode) {
                                EmailAuthMode.LOGIN -> stringResource(id = R.string.email_auth_login_button)
                                EmailAuthMode.SIGN_UP -> stringResource(id = R.string.email_auth_signup_button)
                                EmailAuthMode.RESET_PASSWORD -> stringResource(id = R.string.email_auth_reset_button)
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (uiState is EmailAuthState.Error) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = uiState.message,
                        color = Color.Red,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                when (mode) {
                    EmailAuthMode.LOGIN -> {
                        Text(
                            text = stringResource(id = R.string.email_auth_forgot_password),
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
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
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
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
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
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
                            color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                            fontSize = 13.sp,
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
