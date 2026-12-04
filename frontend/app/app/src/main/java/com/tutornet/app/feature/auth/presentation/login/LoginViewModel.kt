package com.tutornet.app.feature.auth.presentation.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tutornet.app.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEvent(event: LoginUiEvent) {
        when (event) {
            is LoginUiEvent.EmailOrPhoneChanged -> {
                _uiState.update { it.copy(emailOrPhone = event.value, errorMessage = null) }
            }
            is LoginUiEvent.PasswordChanged -> {
                _uiState.update { it.copy(password = event.value, errorMessage = null) }
            }
            is LoginUiEvent.RememberMeToggled -> {
                _uiState.update { it.copy(isRememberMe = event.checked) }
            }
            LoginUiEvent.Submit -> submitLogin()
            LoginUiEvent.SubmitGoogle -> submitGoogleLogin()
            LoginUiEvent.DismissError -> {
                _uiState.update { it.copy(errorMessage = null) }
            }
            LoginUiEvent.NavigationHandled -> {
                _uiState.update { it.copy(isLoginSuccess = false) }
            }
        }
    }

    private fun submitLogin() {
        val currentState = _uiState.value
        if (currentState.emailOrPhone.trim().isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập Email hoặc Số điện thoại") }
            return
        }
        if (currentState.password.trim().isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập Mật khẩu") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.login(currentState.emailOrPhone, currentState.password)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isLoading = false, isLoginSuccess = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Đăng nhập thất bại. Vui lòng thử lại."
                        )
                    }
                }
            )
        }
    }

    private fun submitGoogleLogin() {
        // Google login is not part of the published Android auth contract.
        _uiState.update {
            it.copy(errorMessage = "Đăng nhập Google chưa được Identity cung cấp cho ứng dụng này.")
        }
    }
}
