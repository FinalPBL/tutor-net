package com.tutornet.app.feature.auth.data

import android.content.Context
import com.tutornet.tutornet.BuildConfig
import com.tutornet.app.feature.auth.domain.model.DemoSession
import com.tutornet.app.feature.auth.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RealAuthRepository(context: Context) : AuthRepository {
    private val tokens = SecureTokenStore(context.applicationContext)
    private val _currentSession = MutableStateFlow<DemoSession?>(null)
    override val currentSession: StateFlow<DemoSession?> = _currentSession.asStateFlow()

    override suspend fun login(identifier: String, password: String): Result<DemoSession> =
        requestTokens("/api/v1/auth/login", JSONObject().put("email", identifier.trim()).put("password", password))

    suspend fun refresh(): Result<DemoSession> = withContext(Dispatchers.IO) {
        val refreshToken = tokens.refreshToken() ?: return@withContext Result.failure(AuthTransportException("Session expired. Please sign in again."))
        requestTokens("/api/v1/auth/token/refresh", JSONObject().put("refreshToken", refreshToken))
    }

    override suspend fun logout() = withContext(Dispatchers.IO) {
        val refreshToken = tokens.refreshToken()
        if (refreshToken != null) {
            post("/api/v1/auth/logout", JSONObject().put("refreshToken", refreshToken))
        }
        tokens.clear()
        _currentSession.value = null
    }

    private suspend fun requestTokens(path: String, body: JSONObject): Result<DemoSession> = withContext(Dispatchers.IO) {
        runCatching {
            val json = post(path, body)
            val accessToken = json.optString("accessToken").takeIf(String::isNotBlank)
                ?: throw AuthTransportException("Identity response did not include an access token.")
            val refreshToken = json.optString("refreshToken").takeIf(String::isNotBlank)
                ?: throw AuthTransportException("Identity response did not include a refresh token.")
            tokens.save(accessToken, refreshToken)
            DemoSession(userId = "", displayName = identifierFrom(body), email = identifierFrom(body))
        }
    }

    private fun post(path: String, body: JSONObject): JSONObject {
        val connection = (URL(BuildConfig.API_BASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
        }
        return try {
            val it = connection
            it.outputStream.use { stream -> stream.writer(Charsets.UTF_8).use { writer -> writer.write(body.toString()) } }
            val response = (if (it.responseCode in 200..299) it.inputStream else it.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { reader -> reader.readText() }.orEmpty()
            if (it.responseCode !in 200..299) {
                throw AuthTransportException(JSONObject(response).optString("detail").ifBlank { "Identity request failed (${it.responseCode})." })
            }
            if (response.isBlank()) JSONObject() else JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun identifierFrom(body: JSONObject): String = body.optString("email")
}

class AuthTransportException(message: String) : IllegalStateException(message)
