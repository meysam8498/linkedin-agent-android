package app.linkedinagent.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * OpenAI-compatible chat completions client with clear errors and retry on 429 and 5xx.
 * The API key is read from settings on every call; it is never compiled into the app.
 */
class OpenAiCompatibleClient(
    private val http: OkHttpClient,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LlmClient {

    override suspend fun complete(system: String, user: String, config: LlmConfig): String {
        if (!config.isUsable) throw LlmException.NoKey
        val payload = payload(system, user, config, stream = false)

        var lastError: LlmException? = null
        for (attempt in 0..RetryPolicy.MAX_RETRIES) {
            val result = runCatching { request(payload, config) }
                .getOrElse { error ->
                    if (error is CancellationException) throw error
                    throw mapError(error)
                }
            when (result) {
                is Attempt.Success -> return result.content
                is Attempt.Failure -> {
                    lastError = result.error
                    if (attempt == RetryPolicy.MAX_RETRIES) break
                    if (!result.retryable) throw result.error
                    delay(RetryPolicy.delayMillis(attempt, result.retryAfter))
                }
            }
        }
        throw lastError ?: LlmException.Network
    }

    /**
     * Streams the answer as server-sent events. A provider that ignores "stream": true and
     * sends normal JSON still works: the full text is sent to [onDelta] once.
     */
    override suspend fun completeStream(
        system: String,
        user: String,
        config: LlmConfig,
        onDelta: (String) -> Unit,
    ): String {
        if (!config.isUsable) throw LlmException.NoKey
        val payload = payload(system, user, config, stream = true)

        var lastError: LlmException? = null
        for (attempt in 0..RetryPolicy.MAX_RETRIES) {
            var emitted = false
            val result = runCatching {
                requestStream(payload, config) { delta ->
                    emitted = true
                    onDelta(delta)
                }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                throw mapError(error)
            }
            when (result) {
                is Attempt.Success -> return result.content
                is Attempt.Failure -> {
                    lastError = result.error
                    // Never repeat a request after text is already on screen.
                    if (emitted || attempt == RetryPolicy.MAX_RETRIES) break
                    if (!result.retryable) throw result.error
                    delay(RetryPolicy.delayMillis(attempt, result.retryAfter))
                }
            }
        }
        throw lastError ?: LlmException.Network
    }

    private fun payload(system: String, user: String, config: LlmConfig, stream: Boolean): String =
        buildJsonObject {
            put("model", config.model)
            put("temperature", config.temperature)
            put("max_tokens", config.maxTokens)
            if (stream) put("stream", true)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", system)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", user)
                })
            })
        }.toString()

    private sealed interface Attempt {
        data class Success(val content: String) : Attempt
        data class Failure(val error: LlmException, val retryable: Boolean, val retryAfter: Int? = null) : Attempt
    }

    private fun requestBuilder(config: LlmConfig, accept: String): Request.Builder {
        // Keyless providers get no Authorization header. Optional keys still work when present.
        val builder = Request.Builder()
            .url(config.completionsUrl)
            .header("Accept", accept)
        if (config.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${config.apiKey}")
        return builder
    }

    private suspend fun request(payload: String, config: LlmConfig): Attempt = withContext(dispatcher) {
        val request = requestBuilder(config, "application/json")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()

        val call = http.newCall(request)
        val handle = coroutineContext[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    failureFor(response, response.body.string())
                } else {
                    val content = extractContent(response.body.string())
                    if (content == null) {
                        Attempt.Failure(LlmException.BadResponse("no message content"), retryable = false)
                    } else {
                        Attempt.Success(content)
                    }
                }
            }
        } finally {
            handle?.dispose()
        }
    }

    private suspend fun requestStream(
        payload: String,
        config: LlmConfig,
        onDelta: (String) -> Unit,
    ): Attempt = withContext(dispatcher) {
        val request = requestBuilder(config, "text/event-stream")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()

        val call = http.newCall(request)
        val handle = coroutineContext[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    failureFor(response, response.body.string())
                } else {
                    val contentType = response.header("Content-Type").orEmpty()
                    if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                        // Some compatible servers answer normal JSON even when stream is requested.
                        val content = extractContent(response.body.string())
                        if (content == null) {
                            Attempt.Failure(LlmException.BadResponse("no message content"), retryable = false)
                        } else {
                            onDelta(content)
                            Attempt.Success(content)
                        }
                    } else {
                        val body = response.body
                        val source = body.source()
                        val content = StringBuilder()
                        while (true) {
                            val line = source.readUtf8Line() ?: break
                            val trimmed = line.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            val delta = extractDelta(data)
                            if (!delta.isNullOrEmpty()) {
                                content.append(delta)
                                onDelta(delta)
                            }
                        }
                        if (content.isEmpty()) {
                            Attempt.Failure(LlmException.BadResponse("empty stream"), retryable = false)
                        } else {
                            Attempt.Success(content.toString())
                        }
                    }
                }
            }
        } finally {
            handle?.dispose()
        }
    }

    private fun failureFor(response: Response, body: String): Attempt.Failure {
        val error = when {
            response.code == 401 || response.code == 403 -> LlmException.Unauthorized
            response.code == 429 -> LlmException.RateLimited(
                RetryPolicy.retryAfterSeconds(response.header("Retry-After")) ?: 5,
            )
            else -> LlmException.Server(response.code)
        }
        return Attempt.Failure(
            error = error,
            retryable = RetryPolicy.shouldRetry(response.code),
            retryAfter = RetryPolicy.retryAfterSeconds(response.header("Retry-After")),
        )
    }

    private fun extractContent(body: String): String? = runCatching {
        val root = Json.parseToJsonElement(body).jsonObject
        val choices = root["choices"] as? JsonArray ?: return@runCatching null
        val firstChoice = choices.firstOrNull()?.jsonObject ?: return@runCatching null
        val message = firstChoice["message"]?.jsonObject ?: return@runCatching null
        message["content"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun extractDelta(data: String): String? = runCatching {
        val root = Json.parseToJsonElement(data).jsonObject
        val choices = root["choices"] as? JsonArray ?: return@runCatching null
        val firstChoice = choices.firstOrNull()?.jsonObject ?: return@runCatching null
        val delta = firstChoice["delta"]?.jsonObject ?: return@runCatching null
        delta["content"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    private fun mapError(error: Throwable): LlmException = when (error) {
        is LlmException -> error
        is SocketTimeoutException -> LlmException.Timeout
        is IOException -> LlmException.Network
        is IllegalArgumentException -> LlmException.BadUrl
        else -> LlmException.BadResponse(error.message ?: error::class.java.simpleName)
    }

    private companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
