package com.tutornet.app.feature.auth.domain.repository

import com.tutornet.app.feature.auth.domain.model.DemoSession
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val currentSession: StateFlow<DemoSession?>

    suspend fun login(identifier: String, password: String): Result<DemoSession>

    suspend fun logout()
}
