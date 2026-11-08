package com.tutornet.app.feature.auth.data.fake

import com.tutornet.app.feature.auth.domain.model.DemoSession

object AuthFixtures {
    val DEFAULT_DEMO_USER = DemoSession(
        userId = "user-101",
        displayName = "Minh Anh Nguyễn",
        email = "user@tutornet.com",
        role = "Learner"
    )

    const val DEMO_EMAIL = "user@tutornet.com"
    const val DEMO_PASSWORD = "password123"
}
