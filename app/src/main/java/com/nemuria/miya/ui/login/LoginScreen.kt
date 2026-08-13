package com.nemuria.miya.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nemuria.miya.R
import com.nemuria.miya.ui.theme.MiyaTheme
import com.nemuria.miya.ui.theme.ThemeManager

@Composable
fun LoginScreen(
    viewModel: LoginViewModel = hiltViewModel(),
    themeManager: ThemeManager,
    onLoginSuccess: () -> Unit,
    onNavigateToEmailAuth: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val mainImageUrl by themeManager.currentMainImageUrl.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(uiState) {
        if (uiState is LoginState.Success) {
            onLoginSuccess()
        }
    }

    LoginScreenContent(
        uiState = uiState,
        mainImageUrl = mainImageUrl,
        onGoogleSignInClick = { viewModel.signInWithGoogle(context) },
        onEmailSignInClick = onNavigateToEmailAuth,
    )
}

@Composable
fun LoginScreenContent(
    uiState: LoginState,
    mainImageUrl: String? = null,
    onGoogleSignInClick: () -> Unit,
    onEmailSignInClick: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState) {
        if (uiState is LoginState.Error) {
            snackbarHostState.showSnackbar(uiState.message)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MiyaTheme.colors.background),
        ) {
            // 히어로 영역: 화면 상단 대부분을 채우는 큰 이미지 (HomeScreen 히어로와 동일한 패턴)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                // 이미지가 아직 없을 때(최초 실행, 캐시 없음)도 항상 깔리는 베이스 레이어
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MiyaTheme.colors.primary),
                )
                // 적용 테마 이미지는 로그인한 뒤에야 정해진다. 그때까지 이 자리가
                // 단색으로 비어 있었으므로, 앱에 담아 둔 기본 이미지를 깔고 시작한다.
                // 네트워크를 타지 않아 첫 프레임부터 바로 보인다.
                AsyncImage(
                    model = mainImageUrl ?: R.drawable.miya_login_default,
                    contentDescription = "Miya",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                // 하단이 페이지 배경으로 자연스럽게 이어지는 그라데이션
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.6f to Color.Transparent,
                                    1f to MiyaTheme.colors.background,
                                ),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(text = "✦", color = MiyaTheme.colors.secondary, fontSize = 18.sp)
                    Text(
                        text = stringResource(id = R.string.login_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MiyaTheme.colors.ink,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(id = R.string.login_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MiyaTheme.colors.ink.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(24.dp))

                when (uiState) {
                    is LoginState.Loading -> {
                        CircularProgressIndicator(
                            color = MiyaTheme.colors.primary,
                            modifier = Modifier.size(48.dp),
                        )
                    }

                    else -> {
                        Button(
                            onClick = onEmailSignInClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MiyaTheme.colors.primary,
                                contentColor = MiyaTheme.colors.onPrimary,
                            ),
                        ) {
                            Text(
                                text = stringResource(id = R.string.login_button_email),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = onGoogleSignInClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MiyaTheme.colors.surfaceMuted,
                                contentColor = MiyaTheme.colors.ink,
                            ),
                        ) {
                            Text(
                                text = stringResource(id = R.string.login_button_google),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    MiyaTheme {
        LoginScreenContent(
            uiState = LoginState.Idle,
            mainImageUrl = null,
            onGoogleSignInClick = {},
            onEmailSignInClick = {},
        )
    }
}

@Preview(showBackground = true, name = "로그인 — 진행 중")
@Composable
private fun LoginScreenLoadingPreview() {
    MiyaTheme {
        LoginScreenContent(
            uiState = LoginState.Loading,
            mainImageUrl = null,
            onGoogleSignInClick = {},
            onEmailSignInClick = {},
        )
    }
}

@Preview(showBackground = true, name = "로그인 — 오류")
@Composable
private fun LoginScreenErrorPreview() {
    MiyaTheme {
        LoginScreenContent(
            uiState = LoginState.Error("로그인에 실패했습니다."),
            mainImageUrl = null,
            onGoogleSignInClick = {},
            onEmailSignInClick = {},
        )
    }
}
