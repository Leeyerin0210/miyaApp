package com.nemuria.miya.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiyaTheme.colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (mainImageUrl != null) {
                AsyncImage(
                    model = mainImageUrl,
                    contentDescription = "Miya",
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                // 캐릭터 이미지 URL이 아직 없을 때(최초 실행, 캐시 없음)의 자리 표시자
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .background(MiyaTheme.colors.surfaceA, shape = RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "M",
                        style = MaterialTheme.typography.displayLarge,
                        fontSize = 64.sp,
                        color = MiyaTheme.colors.primary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = stringResource(id = R.string.login_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MiyaTheme.colors.onSurfaceA,
                fontWeight = FontWeight.Bold,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(id = R.string.login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MiyaTheme.colors.onSurfaceA.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(48.dp))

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
                            contentColor = MiyaTheme.colors.background,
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
                            containerColor = MiyaTheme.colors.surfaceB,
                            contentColor = MiyaTheme.colors.onSurfaceB,
                        ),
                    ) {
                        Text(
                            text = stringResource(id = R.string.login_button_google),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (uiState is LoginState.Error) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = uiState.message,
                            color = Color.Red,
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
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
