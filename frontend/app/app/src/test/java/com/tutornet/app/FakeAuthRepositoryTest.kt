package com.tutornet.app

import com.tutornet.app.feature.auth.data.fake.AuthFixtures
import com.tutornet.app.feature.auth.data.fake.FakeAuthRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeAuthRepositoryTest {

    private lateinit var repository: FakeAuthRepository

    @Before
    fun setUp() {
        repository = FakeAuthRepository(simulatedDelayMs = 0L)
    }

    @Test
    fun login_withValidCredentials_returnsSuccessAndSetsSession() = runTest {
        val result = repository.login(AuthFixtures.DEMO_EMAIL, AuthFixtures.DEMO_PASSWORD)

        assertTrue(result.isSuccess)
        val session = result.getOrNull()
        assertNotNull(session)
        assertEquals(AuthFixtures.DEMO_EMAIL, session?.email)
        assertEquals(session, repository.currentSession.value)
    }

    @Test
    fun login_withInvalidCredentials_returnsFailure() = runTest {
        val result = repository.login(AuthFixtures.DEMO_EMAIL, "wrongpassword")

        assertTrue(result.isFailure)
        assertNull(repository.currentSession.value)
    }

    @Test
    fun logout_clearsCurrentSession() = runTest {
        repository.login(AuthFixtures.DEMO_EMAIL, AuthFixtures.DEMO_PASSWORD)
        assertNotNull(repository.currentSession.value)

        repository.logout()
        assertNull(repository.currentSession.value)
    }
}
