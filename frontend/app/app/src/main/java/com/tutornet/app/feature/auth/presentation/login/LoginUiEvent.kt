package com.tutornet.app.feature.auth.presentation.login

sealed interface LoginUiEvent {
    data class EmailOrPhoneChanged(val value: String) : LoginUiEvent
    data class PasswordChanged(val value: String) : LoginUiEvent
    data class RememberMeToggled(val checked: Boolean) : LoginUiEvent
    object Submit : LoginUiEvent
    object SubmitGoogle : LoginUiEvent
    object DismissError : LoginUiEvent
    object NavigationHandled : LoginUiEvent
}
