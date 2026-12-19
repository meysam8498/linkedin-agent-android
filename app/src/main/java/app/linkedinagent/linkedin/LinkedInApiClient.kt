package app.linkedinagent.linkedin

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException

sealed class LinkedInException(message: String) : Exception(message) {
    data object NotConfigured : LinkedInException("LinkedIn app config is incomplete")
    data object Unauthorized : LinkedInException("LinkedIn rejected the token")
    data class RateLimited(val retryAfterSeconds: Int) : LinkedInException("LinkedIn rate limit")
    data class Server(val status: Int) : LinkedInException("LinkedIn server error $status")
    data object Network : LinkedInException("Network error")
    data object Timeout : LinkedInException("Request timed out")
    data class BadResponse(val detail: String) : LinkedInException("Bad response: $detail")
}

/**
 * The three official calls this app makes:
 * exchange an authorization code, refresh a token when LinkedIn provides one, read /v2/userinfo.
 * It does not read posts, comments, inbox or connections: those are not in the self-serve products.
 */
class LinkedInApiClient(
    private val http: OkHttpClient,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun exchangeCode(config: LinkedInConfig, code: String): LinkedInToken {
        if (!config.isComplete) throw LinkedInException.NotConfigured
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", config.redirectUri)
            .add("client_id", config.clientId)
            .add("client_secret", config.clientSecret)
            .build()
        return tokenRequest(body)
    }

    suspend fun refresh(config: LinkedInConfig, refreshToken: String): LinkedInToken {
        if (!config.isComplete) throw LinkedInException.NotConfigured
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", config.clientId)
            .add("client_secret", config.clientSecret)
            .build()
        val token = tokenRequest(body)
        return token.copy(refreshToken = token.refreshToken ?: refreshToken)
    }

    suspend fun userInfo(accessToken: String): LinkedInUser = withContext(dispatcher) {
        val request = Request.Builder()
            .url(LinkedInConfig.USERINFO_URL)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()
        val (code, body, retryAfter) = execute(request)
        if (code == 401 || code == 403) throw LinkedInException.Unauthorized
        if (code == 429) throw LinkedInException.RateLimited(retryAfter ?: 60)
        if (code !in 200..299) throw LinkedInException.Server(code)
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: throw LinkedInException.BadResponse("userinfo is not JSON")
        val subject = root.string("sub")
        if (subject.isBlank()) throw LinkedInException.BadResponse("userinfo has no sub")
        LinkedInUser(
            subject = subject,
            name = root.string("name"),
            email = root.string("email"),
            picture = root.string("picture"),
        )
    }

    private suspend fun tokenRequest(form: FormBody): LinkedInToken = withContext(dispatcher) {
        var lastError: LinkedInException? = null
        for (attempt in 0..1) {
            val request = Request.Builder()
                .url(LinkedInConfig.TOKEN_URL)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .post(form)
                .build()
            val (code, body, retryAfter) = execute(request)
            if (code in 200..299) {
                return@withContext parseToken(body)
            }
            val error = when {
                code == 401 || code == 400 -> LinkedInException.Unauthorized
                code == 429 -> LinkedInException.RateLimited(retryAfter ?: 60)
                else -> LinkedInException.Server(code)
            }
            lastError = error
            if (code == 429 || code in 500..599) {
                delay((retryAfter?.coerceAtMost(10) ?: 1) * 1000L)
            } else {
                throw error
            }
        }
        throw lastError ?: LinkedInException.Network
    }

    private fun parseToken(body: String): LinkedInToken {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: throw LinkedInException.BadResponse("token response is not JSON")
        val accessToken = root.string("access_token")
        if (accessToken.isBlank()) throw LinkedInException.BadResponse("token response has no access_token")
        val expiresIn = root["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        val refresh = root.string("refresh_token").ifBlank { null }
        val scope = root.string("scope")
        return LinkedInToken(
            accessToken = accessToken,
            refreshToken = refresh,
            expiresAtMillis = TokenPolicy.expiryFrom(System.currentTimeMillis(), expiresIn),
            scope = scope,
        )
    }

    private fun execute(request: Request): Triple<Int, String, Int?> = try {
        http.newCall(request).execute().use { response ->
            Triple(
                response.code,
                response.body.string(),
                response.header("Retry-After")?.trim()?.toIntOrNull(),
            )
        }
    } catch (error: SocketTimeoutException) {
        throw LinkedInException.Timeout
    } catch (error: IOException) {
        throw LinkedInException.Network
    }

    private fun JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
}
