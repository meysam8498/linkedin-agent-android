package app.linkedinagent.net

/**
 * Client for an OpenAI-compatible chat completions API. The interface is the isolation layer:
 * no UI or workflow code knows the provider, URL or model.
 */
data class LlmConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val apiKey: String = "",
    val maxTokens: Int = 3000,
    val temperature: Double = 0.7,
    /** False for keyless presets (LLM7, Kilo, OVHcloud): no API key is sent at all. */
    val requiresKey: Boolean = true,
    /** Compact the prompt on the phone before sending it (see TokenSaver). */
    val saveTokens: Boolean = true,
) {
    /** True only for an http(s) URL with no spaces; a typed host without https:// is fixed on save. */
    val hasValidBaseUrl: Boolean
        get() = baseUrl.trim().let { value ->
            value.isNotEmpty() &&
                !value.any { it.isWhitespace() } &&
                (value.startsWith("http://", ignoreCase = true) ||
                    value.startsWith("https://", ignoreCase = true))
        }

    val isUsable: Boolean
        get() = hasValidBaseUrl && model.isNotBlank() && (!requiresKey || apiKey.isNotBlank())

    val completionsUrl: String
        get() {
            val base = normalizeBaseUrl(baseUrl)
            return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"

        /** Adds https:// when the user leaves out the scheme, and drops trailing slashes. */
        fun normalizeBaseUrl(input: String): String {
            val raw = input.trim()
            if (raw.isEmpty()) return raw
            val withScheme = if (raw.contains("://")) raw else "https://$raw"
            return withScheme.trimEnd('/')
        }
    }
}

interface LlmClient {
    suspend fun complete(system: String, user: String, config: LlmConfig): String

    /**
     * Same call, but calls [onDelta] with each new piece of text as it arrives.
     * Clients that cannot stream use the plain request and send the whole text once.
     */
    suspend fun completeStream(
        system: String,
        user: String,
        config: LlmConfig,
        onDelta: (String) -> Unit,
    ): String {
        val text = complete(system, user, config)
        if (text.isNotEmpty()) onDelta(text)
        return text
    }
}

/** Every failure the UI must handle, with enough detail to write a useful message. */
sealed class LlmException(message: String) : Exception(message) {
    data object NoKey : LlmException("No LLM API key")
    data object Unauthorized : LlmException("The LLM API rejected the key")
    data object BadUrl : LlmException("The LLM base URL is not valid")
    data class RateLimited(val retryAfterSeconds: Int) : LlmException("Rate limited")
    data class Server(val status: Int) : LlmException("Server error $status")
    data object Network : LlmException("Network error")
    data object Timeout : LlmException("Request timed out")
    data class BadResponse(val detail: String) : LlmException("Bad response: $detail")
}
