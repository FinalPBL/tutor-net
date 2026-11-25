package com.tutornet.app

import com.tutornet.app.feature.auth.data.fake.AuthFixtures
import com.tutornet.app.feature.auth.data.fake.FakeAuthRepository
import com.tutornet.app.feature.auth.presentation.login.LoginUiEvent
import com.tutornet.app.feature.auth.presentation.login.LoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var repository: FakeAuthRepository
    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeAuthRepository(simulatedDelayMs = 0L)
        viewModel = LoginViewModel(repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun emptyEmail_onSubmit_showsValidationError() = runTest {
        viewModel.onEvent(LoginUiEvent.EmailOrPhoneChanged(""))
        viewModel.onEvent(LoginUiEvent.PasswordChanged("123456"))
        viewModel.onEvent(LoginUiEvent.Submit)

        val state = viewModel.uiState.value
        assertNotNull(state.errorMessage)
        assertFalse(state.isLoginSuccess)
    }

    @Test
    fun validCredentials_onSubmit_triggersSuccessState() = runTest {
        viewModel.onEvent(LoginUiEvent.EmailOrPhoneChanged(AuthFixtures.DEMO_EMAIL))
        viewModel.onEvent(LoginUiEvent.PasswordChanged(AuthFixtures.DEMO_PASSWORD))
        viewModel.onEvent(LoginUiEvent.Submit)

        val state = viewModel.uiState.value
        assertNull(state.errorMessage)
        assertTrue(state.isLoginSuccess)
    }

    @Test
    fun invalidCredentials_onSubmit_showsErrorMessage() = runTest {
        viewModel.onEvent(LoginUiEvent.EmailOrPhoneChanged("wrong@tutornet.com"))
        viewModel.onEvent(LoginUiEvent.PasswordChanged("invalid"))
        viewModel.onEvent(LoginUiEvent.Submit)

        val state = viewModel.uiState.value
        assertNotNull(state.errorMessage)
        assertFalse(state.isLoginSuccess)
    }
}
