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
    val isUsable: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && (!requiresKey || apiKey.isNotBlank())

    val completionsUrl: String
        get() {
            val base = baseUrl.trim().trimEnd('/')
            return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
    }
}

interface LlmClient {
    suspend fun complete(system: String, user: String, config: LlmConfig): String
}

/** Every failure the UI must handle, with enough detail to write a useful message. */
sealed class LlmException(message: String) : Exception(message) {
    data object NoKey : LlmException("No LLM API key")
    data object Unauthorized : LlmException("The LLM API rejected the key")
    data class RateLimited(val retryAfterSeconds: Int) : LlmException("Rate limited")
    data class Server(val status: Int) : LlmException("Server error $status")
    data object Network : LlmException("Network error")
    data object Timeout : LlmException("Request timed out")
    data class BadResponse(val detail: String) : LlmException("Bad response: $detail")
}
