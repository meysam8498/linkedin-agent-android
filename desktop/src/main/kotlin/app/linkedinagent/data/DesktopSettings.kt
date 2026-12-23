package app.linkedinagent.data

import app.linkedinagent.linkedin.LinkedInConfig
import app.linkedinagent.linkedin.LinkedInToken
import app.linkedinagent.linkedin.LinkedInUser
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmPresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

/** Desktop copy of the app settings. Same names as the Android settings class. */
data class AppSettings(
    val language: String = "en",
    val themeMode: String = "system",
    val onboardingDone: Boolean = false,
    val name: String = "",
    val headline: String = "",
    val position: String = "",
    val voiceMarkdown: String = "",
    val llmBaseUrl: String = LlmConfig.DEFAULT_BASE_URL,
    val llmModel: String = LlmConfig.DEFAULT_MODEL,
    val hasLlmApiKey: Boolean = false,
    val saveTokens: Boolean = true,
    val linkedInClientId: String = "",
    val linkedInRedirectUri: String = "",
    val hasLinkedInSecret: Boolean = false,
    val linkedInName: String = "",
    val linkedInEmail: String = "",
    val linkedInSubject: String = "",
    val linkedInTokenExpiresAt: Long = 0L,
    val hasRefreshToken: Boolean = false,
    val totalTokensEstimated: Long = 0L,
    val tokensByWorkflow: Map<String, Long> = emptyMap(),
    val tokensByProvider: Map<String, Long> = emptyMap(),
    /** Scores after the humanizer, newest last. Kept for the last 30 drafts. */
    val humanScores: List<Int> = emptyList(),
) {
    val isLinkedInConnected: Boolean get() = linkedInSubject.isNotBlank()
    val hasVoice: Boolean get() = voiceMarkdown.isNotBlank()
    val llmKeyless: Boolean get() = LlmPresets.needsNoKey(llmBaseUrl)
    val hasProfileContext: Boolean get() = headline.isNotBlank() && position.isNotBlank()
}

/**
 * File-based settings for the desktop app. It has the same method names as the Android
 * repository, so the shared LinkedIn auth manager and backup code work without changes.
 */
class SettingsRepository(
    private val dir: File,
    private val secrets: SecretStore,
) {
    private val file = File(dir, "settings.json")
    private val values: MutableMap<String, JsonElement> = loadValues()

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun updateProfile(name: String, headline: String, position: String) {
        putString(KEY_NAME, name)
        putString(KEY_HEADLINE, headline)
        putString(KEY_POSITION, position)
        flush()
    }

    fun setLanguage(language: String) {
        putString(KEY_LANGUAGE, language)
        flush()
    }

    fun setThemeMode(mode: String) {
        putString(KEY_THEME_MODE, mode)
        flush()
    }

    fun setVoice(markdown: String) {
        putString(KEY_VOICE, markdown)
        flush()
    }

    fun saveLlmConfig(baseUrl: String, model: String, apiKey: String?) {
        putString(KEY_LLM_BASE_URL, LlmConfig.normalizeBaseUrl(baseUrl).ifBlank { LlmConfig.DEFAULT_BASE_URL })
        putString(KEY_LLM_MODEL, model.trim().ifBlank { LlmConfig.DEFAULT_MODEL })
        if (!apiKey.isNullOrBlank()) secrets.put(SECRET_LLM_KEY, apiKey.trim())
        flush()
    }

    fun setTokenSaving(enabled: Boolean) {
        values[KEY_TOKEN_SAVING] = JsonPrimitive(enabled)
        flush()
    }

    fun addTokens(count: Int, workflow: String? = null, provider: String? = null) {
        if (count <= 0) return
        values[KEY_TOTAL_TOKENS] = JsonPrimitive(getLong(KEY_TOTAL_TOKENS) + count)
        if (!workflow.isNullOrBlank()) {
            val map = parseCounts(values[KEY_TOKENS_BY_WORKFLOW]).toMutableMap()
            map[workflow] = (map[workflow] ?: 0L) + count
            values[KEY_TOKENS_BY_WORKFLOW] = encodeCounts(map)
        }
        if (!provider.isNullOrBlank()) {
            val map = parseCounts(values[KEY_TOKENS_BY_PROVIDER]).toMutableMap()
            map[provider] = (map[provider] ?: 0L) + count
            values[KEY_TOKENS_BY_PROVIDER] = encodeCounts(map)
        }
        flush()
    }

    fun resetTokens() {
        values[KEY_TOTAL_TOKENS] = JsonPrimitive(0L)
        values.remove(KEY_TOKENS_BY_WORKFLOW)
        values.remove(KEY_TOKENS_BY_PROVIDER)
        flush()
    }

    /** Saves the humanizer score of one draft. Keeps only the last 30 scores. */
    fun addHumanScore(score: Int) {
        if (score <= 0) return
        val next = (_settings.value.humanScores + score).takeLast(HUMAN_SCORE_HISTORY)
        putString(KEY_HUMAN_SCORES, next.joinToString(","))
        flush()
    }

    fun clearLlmKey() {
        secrets.remove(SECRET_LLM_KEY)
        refresh()
    }

    fun saveLinkedInConfig(clientId: String, redirectUri: String, clientSecret: String?) {
        putString(KEY_LINKEDIN_CLIENT_ID, clientId.trim())
        putString(KEY_LINKEDIN_REDIRECT_URI, redirectUri.trim())
        if (!clientSecret.isNullOrBlank()) secrets.put(SECRET_LINKEDIN_SECRET, clientSecret.trim())
        flush()
    }

    fun setLinkedInSession(user: LinkedInUser, token: LinkedInToken) {
        putString(KEY_LINKEDIN_NAME, user.name)
        putString(KEY_LINKEDIN_EMAIL, user.email)
        putString(KEY_LINKEDIN_SUBJECT, user.subject)
        values[KEY_LINKEDIN_EXPIRES_AT] = JsonPrimitive(token.expiresAtMillis)
        values[KEY_LINKEDIN_HAS_REFRESH] = JsonPrimitive(token.refreshToken != null)
        flush()
    }

    fun markLinkedInToken(token: LinkedInToken) {
        values[KEY_LINKEDIN_EXPIRES_AT] = JsonPrimitive(token.expiresAtMillis)
        values[KEY_LINKEDIN_HAS_REFRESH] = JsonPrimitive(token.refreshToken != null)
        flush()
    }

    fun clearLinkedInSession() {
        listOf(
            KEY_LINKEDIN_NAME, KEY_LINKEDIN_EMAIL, KEY_LINKEDIN_SUBJECT,
            KEY_LINKEDIN_EXPIRES_AT, KEY_LINKEDIN_HAS_REFRESH,
        ).forEach { values.remove(it) }
        flush()
    }

    /** Restores the non-secret settings from a backup file. Keys and tokens are not touched. */
    fun applyBackup(
        language: String,
        name: String,
        headline: String,
        position: String,
        voiceMarkdown: String,
        llmBaseUrl: String,
        llmModel: String,
        saveTokens: Boolean,
        linkedInClientId: String,
        linkedInRedirectUri: String,
    ) {
        val current = _settings.value
        putString(KEY_LANGUAGE, if (language in setOf("fa", "es", "ar", "fr")) language else "en")
        putString(KEY_NAME, name.trim())
        putString(KEY_HEADLINE, headline.trim())
        putString(KEY_POSITION, position.trim())
        putString(KEY_VOICE, voiceMarkdown)
        putString(KEY_LLM_BASE_URL, LlmConfig.normalizeBaseUrl(llmBaseUrl).ifBlank { LlmConfig.DEFAULT_BASE_URL })
        putString(KEY_LLM_MODEL, llmModel.trim().ifBlank { LlmConfig.DEFAULT_MODEL })
        values[KEY_TOKEN_SAVING] = JsonPrimitive(saveTokens)
        putString(KEY_LINKEDIN_CLIENT_ID, linkedInClientId.trim())
        putString(KEY_LINKEDIN_REDIRECT_URI, linkedInRedirectUri.trim())
        values[KEY_ONBOARDING_DONE] = JsonPrimitive(
            current.onboardingDone || (headline.isNotBlank() && position.isNotBlank()),
        )
        flush()
    }

    fun setPendingOAuthState(state: String) {
        putString(KEY_PENDING_OAUTH_STATE, state)
        flush()
    }

    fun takePendingOAuthState(): String? {
        val state = getString(KEY_PENDING_OAUTH_STATE).ifBlank { null }
        if (state != null) {
            values.remove(KEY_PENDING_OAUTH_STATE)
            flush()
        }
        return state
    }

    fun llmApiKey(): String = secrets.get(SECRET_LLM_KEY).orEmpty()

    fun llmConfig(): LlmConfig = LlmConfig(
        baseUrl = _settings.value.llmBaseUrl,
        model = _settings.value.llmModel,
        apiKey = llmApiKey(),
        requiresKey = !LlmPresets.needsNoKey(_settings.value.llmBaseUrl),
        saveTokens = _settings.value.saveTokens,
    )

    fun linkedInConfig(): LinkedInConfig = LinkedInConfig(
        clientId = _settings.value.linkedInClientId,
        clientSecret = secrets.get(SECRET_LINKEDIN_SECRET).orEmpty(),
        redirectUri = _settings.value.linkedInRedirectUri,
    )

    private fun load(): AppSettings = AppSettings(
        language = getString(KEY_LANGUAGE).ifBlank { "en" },
        themeMode = getString(KEY_THEME_MODE).ifBlank { "system" },
        onboardingDone = getBool(KEY_ONBOARDING_DONE),
        name = getString(KEY_NAME),
        headline = getString(KEY_HEADLINE),
        position = getString(KEY_POSITION),
        voiceMarkdown = getString(KEY_VOICE),
        llmBaseUrl = getString(KEY_LLM_BASE_URL).ifBlank { LlmConfig.DEFAULT_BASE_URL },
        llmModel = getString(KEY_LLM_MODEL).ifBlank { LlmConfig.DEFAULT_MODEL },
        hasLlmApiKey = !secrets.get(SECRET_LLM_KEY).isNullOrBlank(),
        saveTokens = if (KEY_TOKEN_SAVING in values) getBool(KEY_TOKEN_SAVING) else true,
        linkedInClientId = getString(KEY_LINKEDIN_CLIENT_ID),
        linkedInRedirectUri = getString(KEY_LINKEDIN_REDIRECT_URI),
        hasLinkedInSecret = !secrets.get(SECRET_LINKEDIN_SECRET).isNullOrBlank(),
        linkedInName = getString(KEY_LINKEDIN_NAME),
        linkedInEmail = getString(KEY_LINKEDIN_EMAIL),
        linkedInSubject = getString(KEY_LINKEDIN_SUBJECT),
        linkedInTokenExpiresAt = getLong(KEY_LINKEDIN_EXPIRES_AT),
        hasRefreshToken = getBool(KEY_LINKEDIN_HAS_REFRESH),
        totalTokensEstimated = getLong(KEY_TOTAL_TOKENS),
        tokensByWorkflow = parseCounts(values[KEY_TOKENS_BY_WORKFLOW]),
        tokensByProvider = parseCounts(values[KEY_TOKENS_BY_PROVIDER]),
        humanScores = getString(KEY_HUMAN_SCORES)
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .takeLast(HUMAN_SCORE_HISTORY),
    )

    private fun loadValues(): MutableMap<String, JsonElement> {
        val raw = runCatching { file.readText() }.getOrNull() ?: return mutableMapOf()
        return runCatching {
            Json.parseToJsonElement(raw).jsonObject.toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun flush() {
        dir.mkdirs()
        file.writeText(buildJsonObject { values.forEach { (key, value) -> put(key, value) } }.toString())
        refresh()
    }

    private fun refresh() {
        _settings.value = load()
    }

    private fun putString(key: String, value: String) {
        values[key] = JsonPrimitive(value)
    }

    private fun getString(key: String): String =
        (values[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun getBool(key: String): Boolean =
        (values[key] as? JsonPrimitive)?.booleanOrNull ?: false

    private fun getLong(key: String): Long =
        (values[key] as? JsonPrimitive)?.longOrNull ?: 0L

    private fun parseCounts(raw: JsonElement?): Map<String, Long> {
        val obj = raw as? JsonObject ?: return emptyMap()
        return obj.mapNotNull { (key, value) ->
            (value as? JsonPrimitive)?.longOrNull?.let { key to it }
        }.toMap()
    }

    private fun encodeCounts(map: Map<String, Long>): JsonObject = buildJsonObject {
        for ((key, value) in map) put(key, value)
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_NAME = "name"
        const val KEY_HEADLINE = "headline"
        const val KEY_POSITION = "position"
        const val KEY_VOICE = "voice_md"
        const val KEY_LLM_BASE_URL = "llm_base_url"
        const val KEY_LLM_MODEL = "llm_model"
        const val KEY_TOKEN_SAVING = "token_saving"
        const val KEY_LINKEDIN_CLIENT_ID = "linkedin_client_id"
        const val KEY_LINKEDIN_REDIRECT_URI = "linkedin_redirect_uri"
        const val KEY_LINKEDIN_NAME = "linkedin_name"
        const val KEY_LINKEDIN_EMAIL = "linkedin_email"
        const val KEY_LINKEDIN_SUBJECT = "linkedin_subject"
        const val KEY_LINKEDIN_EXPIRES_AT = "linkedin_expires_at"
        const val KEY_LINKEDIN_HAS_REFRESH = "linkedin_has_refresh"
        const val KEY_PENDING_OAUTH_STATE = "pending_oauth_state"
        const val KEY_TOTAL_TOKENS = "total_tokens_estimated"
        const val KEY_TOKENS_BY_WORKFLOW = "tokens_by_workflow"
        const val KEY_TOKENS_BY_PROVIDER = "tokens_by_provider"
        const val KEY_HUMAN_SCORES = "human_scores"
        const val HUMAN_SCORE_HISTORY = 30
        const val SECRET_LLM_KEY = "llm_api_key"
        const val SECRET_LINKEDIN_SECRET = "linkedin_client_secret"
    }
}
