package com.tutornet.app.feature.auth.presentation.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tutornet.app.core.design.component.TutorNetButton
import com.tutornet.app.core.design.component.TutorNetButtonVariant
import com.tutornet.app.core.design.component.TutorNetCard
import com.tutornet.app.core.design.component.TutorNetTextField
import com.tutornet.app.core.design.theme.BackgroundLight
import com.tutornet.app.core.design.theme.PrimaryBurgundy
import com.tutornet.app.core.design.theme.TutorNETTheme

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    onEvent: (LoginUiEvent) -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = BackgroundLight
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
        ) {
            // Header Section (Burgundy Background #6C1111)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PrimaryBurgundy)
                    .padding(horizontal = 24.dp, vertical = 32.dp)
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📚",
                            fontSize = 24.sp,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(
                            text = "TutorNET",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Chào mừng trở lại",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Học cùng nhau. Tiến xa hơn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Main White Card Area (Overlapping Below Header)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                TutorNetCard(
                    isOutlined = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Đăng nhập",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Email / Phone Input
                        TutorNetTextField(
                            value = uiState.emailOrPhone,
                            onValueChange = { onEvent(LoginUiEvent.EmailOrPhoneChanged(it)) },
                            label = "Email hoặc Số điện thoại",
                            placeholder = "user@tutornet.com hoặc 0912345678",
                            errorMessage = uiState.errorMessage,
                            enabled = !uiState.isLoading
                        )

                        // Password Input
                        TutorNetTextField(
                            value = uiState.password,
                            onValueChange = { onEvent(LoginUiEvent.PasswordChanged(it)) },
                            label = "Mật khẩu",
                            placeholder = "••••••••",
                            isPassword = true,
                            enabled = !uiState.isLoading
                        )

                        // Remember Me + Forgot Password Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = uiState.isRememberMe,
                                    onCheckedChange = { onEvent(LoginUiEvent.RememberMeToggled(it)) },
                                    enabled = !uiState.isLoading,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = PrimaryBurgundy
                                    )
                                )
                                Text(
                                    text = "Ghi nhớ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                text = "Quên mật khẩu?",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBurgundy,
                                modifier = Modifier.clickable(enabled = !uiState.isLoading) {
                                    onNavigateToForgotPassword()
                                }
                            )
                        }

                        // Submit Button
                        TutorNetButton(
                            text = "Đăng nhập",
                            onClick = { onEvent(LoginUiEvent.Submit) },
                            isLoading = uiState.isLoading,
                            enabled = !uiState.isLoading
                        )

                        // OR Divider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = "HOẶC",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        // Social Button - Continue with Google
                        TutorNetButton(
                            text = "Tiếp tục với Google",
                            onClick = { onEvent(LoginUiEvent.SubmitGoogle) },
                            variant = TutorNetButtonVariant.SocialGoogle,
                            enabled = !uiState.isLoading
                        )
                    }
                }
            }

            // Footer Link: Sign Up
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chưa có tài khoản? ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Đăng ký ngay",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBurgundy,
                    modifier = Modifier.clickable { onNavigateToRegister() }
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "LoginScreen - Idle")
@Composable
fun LoginScreenPreviewIdle() {
    TutorNETTheme {
        LoginScreen(
            uiState = LoginUiState(emailOrPhone = "user@tutornet.com"),
            onEvent = {},
            onNavigateToRegister = {},
            onNavigateToForgotPassword = {}
        )
    }
}

@Preview(showBackground = true, name = "LoginScreen - Loading")
@Composable
fun LoginScreenPreviewLoading() {
    TutorNETTheme {
        LoginScreen(
            uiState = LoginUiState(
                emailOrPhone = "user@tutornet.com",
                password = "password123",
                isLoading = true
            ),
            onEvent = {},
            onNavigateToRegister = {},
            onNavigateToForgotPassword = {}
        )
    }
}

@Preview(showBackground = true, name = "LoginScreen - Error")
@Composable
fun LoginScreenPreviewError() {
    TutorNETTheme {
        LoginScreen(
            uiState = LoginUiState(
                emailOrPhone = "wrong@tutornet.com",
                errorMessage = "Tên đăng nhập hoặc mật khẩu không chính xác."
            ),
            onEvent = {},
            onNavigateToRegister = {},
            onNavigateToForgotPassword = {}
        )
    }
}
