package com.insuranceai.loginsentinel.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Instant

class LoginStatusRepository(
    private val client: OkHttpClient = defaultClient
) {

    suspend fun fetch(endpointUrl: String): FetchResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(endpointUrl)
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                parseResponse(response)
            }
        } catch (ioError: IOException) {
            FetchResult.Failure(message = ioError.localizedMessage ?: "Network error")
        } catch (error: Exception) {
            FetchResult.Failure(message = error.localizedMessage ?: "Unexpected error")
        }
    }

    private fun parseResponse(response: Response): FetchResult {
        val bodyString = response.body?.string()
            ?: return FetchResult.Failure("Empty response", response.code)

        val parsed = try {
            json.decodeFromString<LoginStatusResponse>(bodyString)
        } catch (error: Exception) {
            return FetchResult.Failure("Malformed JSON", response.code)
        }

        if (!parsed.success) {
            return FetchResult.Failure("Endpoint reported failure", response.code)
        }

        val payload = parsed.data
            ?: return FetchResult.Failure("Missing data payload", response.code)

        val normalizedState = payload.state.lowercase()
        val loginState = when (normalizedState) {
            "logged_in" -> LoginState.LOGGED_IN
            "logged_out" -> LoginState.LOGGED_OUT
            else -> return FetchResult.Failure("Unknown state: ${payload.state}", response.code)
        }

        val updatedAt = try {
            Instant.parse(payload.updatedAt)
        } catch (error: Exception) {
            return FetchResult.Failure("Invalid timestamp", response.code)
        }

        return FetchResult.Success(
            LoginSnapshot(
                state = loginState,
                notifyType = payload.notifyType,
                updatedAt = updatedAt,
                rawJson = bodyString,
                statusCode = response.code
            )
        )
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val defaultClient = OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .build()
    }
}

data class LoginSnapshot(
    val state: LoginState,
    val notifyType: Int,
    val updatedAt: Instant,
    val rawJson: String,
    val statusCode: Int
)

sealed class FetchResult {
    data class Success(val snapshot: LoginSnapshot) : FetchResult()
    data class Failure(val message: String, val statusCode: Int? = null) : FetchResult()
}
