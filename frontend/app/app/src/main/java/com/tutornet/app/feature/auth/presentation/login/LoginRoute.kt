package com.tutornet.app.feature.auth.presentation.login

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun LoginRoute(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(uiState.isLoginSuccess) {
        if (uiState.isLoginSuccess) {
            Toast.makeText(context, "Đăng nhập thành công!", Toast.LENGTH_SHORT).show()
            viewModel.onEvent(LoginUiEvent.NavigationHandled)
            onLoginSuccess()
        }
    }

    LoginScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onNavigateToRegister = {
            Toast.makeText(context, "Màn hình Đăng ký đang được phát triển.", Toast.LENGTH_SHORT).show()
            onNavigateToRegister()
        },
        onNavigateToForgotPassword = {
            Toast.makeText(context, "Màn hình Quên mật khẩu đang được phát triển.", Toast.LENGTH_SHORT).show()
            onNavigateToForgotPassword()
        },
        modifier = modifier
    )
}
