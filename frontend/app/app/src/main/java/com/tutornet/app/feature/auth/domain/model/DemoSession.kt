package com.tutornet.app.feature.auth.domain.model

data class DemoSession(
    val userId: String,
    val displayName: String,
    val email: String,
    val role: String = "Learner"
)
