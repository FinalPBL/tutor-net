package com.tutornet.app.feature.auth.presentation.login

data class LoginUiState(
    val emailOrPhone: String = "",
    val password: String = "",
    val isRememberMe: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isLoginSuccess: Boolean = false,
    val isGoogleAuthPending: Boolean = false
)
