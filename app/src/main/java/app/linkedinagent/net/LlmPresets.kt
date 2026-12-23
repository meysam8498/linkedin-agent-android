package app.linkedinagent.net

/**
 * A free OpenAI-compatible provider. Choosing it fills the base URL and model.
 * Keyed presets need the user's own API key (never bundled). Keyless presets work with no
 * key at all, with lower limits; a key is optional and raises the limits.
 */
data class LlmPreset(
    val name: String,
    val baseUrl: String,
    val model: String,
    val keyPage: String,
    val keyless: Boolean = false,
    /** True for a model server on this computer (Ollama, LM Studio). No cloud call. */
    val local: Boolean = false,
)

object LlmPresets {
    /** Model ids can change; the model field stays editable in Settings. */
    val KEYED: List<LlmPreset> = listOf(
        LlmPreset(
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            model = "openai/gpt-oss-120b",
            keyPage = "console.groq.com/keys",
        ),
        LlmPreset(
            name = "Google AI Studio",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            model = "gemini-3.8-flash",
            keyPage = "aistudio.google.com/apikey",
        ),
        LlmPreset(
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            model = "google/gemma-4-31b-it:free",
            keyPage = "openrouter.ai/keys",
        ),
    )

    /**
     * Anonymous routes that answered a real chat completion on 2026-12-19.
     * They are slow and rate limited, and the provider may log prompts.
     */
    val KEYLESS: List<LlmPreset> = listOf(
        LlmPreset(
            name = "LLM7",
            baseUrl = "https://api.llm7.io/v1",
            model = "turbo",
            keyPage = "token.llm7.io",
            keyless = true,
        ),
        LlmPreset(
            name = "Kilo Gateway",
            baseUrl = "https://api.kilo.ai/api/gateway",
            model = "kilo-auto/free",
            keyPage = "kilo.ai",
            keyless = true,
        ),
        LlmPreset(
            name = "OVHcloud",
            baseUrl = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1",
            model = "Mistral-Small-3.2-24B-Instruct-2506",
            keyPage = "endpoints.ai.cloud.ovh.net",
            keyless = true,
        ),
    )

    /**
     * Model servers that run on the same computer. No key and no cloud provider.
     * The desktop app shows these. They never fall back to a cloud provider.
     */
    val LOCAL: List<LlmPreset> = listOf(
        LlmPreset(
            name = "Ollama",
            baseUrl = "http://localhost:11434/v1",
            model = "llama3.2",
            keyPage = "ollama.com/download",
            keyless = true,
            local = true,
        ),
        LlmPreset(
            name = "LM Studio",
            baseUrl = "http://localhost:1234/v1",
            model = "local-model",
            keyPage = "lmstudio.ai",
            keyless = true,
            local = true,
        ),
    )

    val FREE: List<LlmPreset> = KEYED + KEYLESS

    /** True when the base URL is one of the keyless presets. */
    fun isKeyless(baseUrl: String): Boolean {
        val url = LlmConfig.normalizeBaseUrl(baseUrl)
        return KEYLESS.any { it.baseUrl == url }
    }

    /** True when the base URL is a model server on this computer. */
    fun isLocal(baseUrl: String): Boolean {
        val url = LlmConfig.normalizeBaseUrl(baseUrl)
        return LOCAL.any { it.baseUrl == url }
    }

    /** True when no API key is needed: a keyless preset or a local model server. */
    fun needsNoKey(baseUrl: String): Boolean = isKeyless(baseUrl) || isLocal(baseUrl)

    /** Name of the keyless preset for this base URL, or null for any other URL. */
    fun keylessName(baseUrl: String): String? {
        val url = LlmConfig.normalizeBaseUrl(baseUrl)
        return KEYLESS.firstOrNull { it.baseUrl == url }?.name
    }

    /** Short provider name for a base URL, or the normalized URL when it is a custom one. */
    fun providerName(baseUrl: String): String {
        val url = LlmConfig.normalizeBaseUrl(baseUrl)
        return (FREE + LOCAL).firstOrNull { it.baseUrl == url }?.name ?: url
    }

    /** The other keyless presets to try, in order, when the current one is rate limited. */
    fun keylessFallbacks(baseUrl: String): List<LlmPreset> {
        val url = LlmConfig.normalizeBaseUrl(baseUrl)
        if (KEYLESS.none { it.baseUrl == url }) return emptyList()
        return KEYLESS.filter { it.baseUrl != url }
    }
}
