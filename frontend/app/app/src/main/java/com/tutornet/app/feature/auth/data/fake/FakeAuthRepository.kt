package com.tutornet.app.feature.auth.data.fake

import com.tutornet.app.feature.auth.domain.model.DemoSession
import com.tutornet.app.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeAuthRepository(
    private val simulatedDelayMs: Long = 300L
) : AuthRepository {

    private val _currentSession = MutableStateFlow<DemoSession?>(null)
    override val currentSession: StateFlow<DemoSession?> = _currentSession.asStateFlow()

    override suspend fun login(identifier: String, password: String): Result<DemoSession> {
        if (simulatedDelayMs > 0) {
            delay(simulatedDelayMs)
        }

        val trimmedIdentifier = identifier.trim()
        val isValidEmailOrPhone = trimmedIdentifier.equals(AuthFixtures.DEMO_EMAIL, ignoreCase = true) ||
                trimmedIdentifier == "0912345678" ||
                trimmedIdentifier.contains("@") // Accept valid email format for demo

        return if (isValidEmailOrPhone && password == AuthFixtures.DEMO_PASSWORD) {
            val session = AuthFixtures.DEFAULT_DEMO_USER.copy(
                email = if (trimmedIdentifier.contains("@")) trimmedIdentifier else AuthFixtures.DEMO_EMAIL
            )
            _currentSession.value = session
            Result.success(session)
        } else {
            Result.failure(IllegalArgumentException("Tên đăng nhập hoặc mật khẩu không chính xác."))
        }
    }

    override suspend fun logout() {
        _currentSession.value = null
    }
}
