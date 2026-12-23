package app.linkedinagent.data

import android.content.Context
import android.content.SharedPreferences
import app.linkedinagent.linkedin.LinkedInConfig
import app.linkedinagent.linkedin.LinkedInToken
import app.linkedinagent.linkedin.LinkedInUser
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmPresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Everything the app remembers, except secrets. Secrets live in [SecretStore] and only a
 * "has key" flag is exposed to the UI.
 */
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
    val weeklyReminder: Boolean = false,
    val crashOptIn: Boolean = false,
    val crashDsn: String = "",
    /** Scores after the humanizer, newest last. Kept for the last 30 drafts. */
    val humanScores: List<Int> = emptyList(),
) {
    val isLinkedInConnected: Boolean get() = linkedInSubject.isNotBlank()
    val hasVoice: Boolean get() = voiceMarkdown.isNotBlank()
    val llmKeyless: Boolean get() = LlmPresets.needsNoKey(llmBaseUrl)
    val hasProfileContext: Boolean get() = headline.isNotBlank() && position.isNotBlank()
}

class SettingsRepository internal constructor(
    private val prefs: SharedPreferences,
    private val secrets: SecretStore,
) {
    constructor(context: Context, secrets: SecretStore) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        secrets,
    )

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun updateProfile(name: String, headline: String, position: String) {
        prefs.edit()
            .putString(KEY_NAME, name)
            .putString(KEY_HEADLINE, headline)
            .putString(KEY_POSITION, position)
            .apply()
        refresh()
    }

    fun finishOnboarding(name: String, headline: String, position: String, voice: String) {
        prefs.edit()
            .putString(KEY_NAME, name)
            .putString(KEY_HEADLINE, headline)
            .putString(KEY_POSITION, position)
            .putString(KEY_VOICE, voice)
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .apply()
        refresh()
    }

    fun setLanguage(language: String) {
        prefs.edit().putString(KEY_LANGUAGE, language).apply()
        refresh()
    }

    fun setThemeMode(mode: String) {
        prefs.edit().putString(KEY_THEME_MODE, mode).apply()
        refresh()
    }

    fun setVoice(markdown: String) {
        prefs.edit().putString(KEY_VOICE, markdown).apply()
        refresh()
    }

    /** A blank secret keeps the current one, so the field can stay empty in Settings. */
    fun saveLlmConfig(baseUrl: String, model: String, apiKey: String?) {
        prefs.edit()
            .putString(KEY_LLM_BASE_URL, LlmConfig.normalizeBaseUrl(baseUrl).ifBlank { LlmConfig.DEFAULT_BASE_URL })
            .putString(KEY_LLM_MODEL, model.trim().ifBlank { LlmConfig.DEFAULT_MODEL })
            .apply()
        if (!apiKey.isNullOrBlank()) secrets.put(SECRET_LLM_KEY, apiKey.trim())
        refresh()
    }

    fun setTokenSaving(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TOKEN_SAVING, enabled).apply()
        refresh()
    }

    fun addTokens(count: Int, workflow: String? = null, provider: String? = null) {
        if (count <= 0) return
        val current = prefs.getLong(KEY_TOTAL_TOKENS, 0L)
        val editor = prefs.edit().putLong(KEY_TOTAL_TOKENS, current + count)
        if (!workflow.isNullOrBlank()) {
            val map = parseCounts(prefs.getString(KEY_TOKENS_BY_WORKFLOW, null))
            map[workflow] = (map[workflow] ?: 0L) + count
            editor.putString(KEY_TOKENS_BY_WORKFLOW, encodeCounts(map))
        }
        if (!provider.isNullOrBlank()) {
            val map = parseCounts(prefs.getString(KEY_TOKENS_BY_PROVIDER, null))
            map[provider] = (map[provider] ?: 0L) + count
            editor.putString(KEY_TOKENS_BY_PROVIDER, encodeCounts(map))
        }
        editor.apply()
        refresh()
    }

    fun resetTokens() {
        prefs.edit()
            .putLong(KEY_TOTAL_TOKENS, 0L)
            .remove(KEY_TOKENS_BY_WORKFLOW)
            .remove(KEY_TOKENS_BY_PROVIDER)
            .apply()
        refresh()
    }

    fun setWeeklyReminder(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEEKLY_REMINDER, enabled).apply()
        refresh()
    }

    /** Saves the humanizer score of one draft. Keeps only the last 30 scores. */
    fun addHumanScore(score: Int) {
        if (score <= 0) return
        val next = (_settings.value.humanScores + score).takeLast(HUMAN_SCORE_HISTORY)
        prefs.edit().putString(KEY_HUMAN_SCORES, next.joinToString(",")).apply()
        refresh()
    }

    fun setCrashReporting(enabled: Boolean, dsn: String) {
        prefs.edit()
            .putBoolean(KEY_CRASH_OPT_IN, enabled)
            .putString(KEY_CRASH_DSN, dsn.trim())
            .apply()
        refresh()
    }

    fun clearLlmKey() {
        secrets.remove(SECRET_LLM_KEY)
        refresh()
    }

    fun saveLinkedInConfig(clientId: String, redirectUri: String, clientSecret: String?) {
        prefs.edit()
            .putString(KEY_LINKEDIN_CLIENT_ID, clientId.trim())
            .putString(KEY_LINKEDIN_REDIRECT_URI, redirectUri.trim())
            .apply()
        if (!clientSecret.isNullOrBlank()) secrets.put(SECRET_LINKEDIN_SECRET, clientSecret.trim())
        refresh()
    }

    fun setLinkedInSession(user: LinkedInUser, token: LinkedInToken) {
        prefs.edit()
            .putString(KEY_LINKEDIN_NAME, user.name)
            .putString(KEY_LINKEDIN_EMAIL, user.email)
            .putString(KEY_LINKEDIN_SUBJECT, user.subject)
            .putLong(KEY_LINKEDIN_EXPIRES_AT, token.expiresAtMillis)
            .putBoolean(KEY_LINKEDIN_HAS_REFRESH, token.refreshToken != null)
            .apply()
        refresh()
    }

    fun markLinkedInToken(token: LinkedInToken) {
        prefs.edit()
            .putLong(KEY_LINKEDIN_EXPIRES_AT, token.expiresAtMillis)
            .putBoolean(KEY_LINKEDIN_HAS_REFRESH, token.refreshToken != null)
            .apply()
        refresh()
    }

    fun clearLinkedInSession() {
        prefs.edit()
            .remove(KEY_LINKEDIN_NAME)
            .remove(KEY_LINKEDIN_EMAIL)
            .remove(KEY_LINKEDIN_SUBJECT)
            .remove(KEY_LINKEDIN_EXPIRES_AT)
            .remove(KEY_LINKEDIN_HAS_REFRESH)
            .apply()
        refresh()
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
        prefs.edit()
            .putString(KEY_LANGUAGE, if (language in setOf("fa", "es", "ar", "fr")) language else "en")
            .putString(KEY_NAME, name.trim())
            .putString(KEY_HEADLINE, headline.trim())
            .putString(KEY_POSITION, position.trim())
            .putString(KEY_VOICE, voiceMarkdown)
            .putString(KEY_LLM_BASE_URL, LlmConfig.normalizeBaseUrl(llmBaseUrl).ifBlank { LlmConfig.DEFAULT_BASE_URL })
            .putString(KEY_LLM_MODEL, llmModel.trim().ifBlank { LlmConfig.DEFAULT_MODEL })
            .putBoolean(KEY_TOKEN_SAVING, saveTokens)
            .putString(KEY_LINKEDIN_CLIENT_ID, linkedInClientId.trim())
            .putString(KEY_LINKEDIN_REDIRECT_URI, linkedInRedirectUri.trim())
            .putBoolean(KEY_ONBOARDING_DONE, current.onboardingDone || (headline.isNotBlank() && position.isNotBlank()))
            .apply()
        refresh()
    }

    /** Saved so a sign-in that returns after the app process was killed still passes the state check. */
    fun setPendingOAuthState(state: String) {
        prefs.edit().putString(KEY_PENDING_OAUTH_STATE, state).apply()
    }

    fun takePendingOAuthState(): String? {
        val state = prefs.getString(KEY_PENDING_OAUTH_STATE, null)
        if (state != null) prefs.edit().remove(KEY_PENDING_OAUTH_STATE).apply()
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
        language = prefs.getString(KEY_LANGUAGE, "en") ?: "en",
        themeMode = prefs.getString(KEY_THEME_MODE, "system") ?: "system",
        onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
        name = prefs.getString(KEY_NAME, "").orEmpty(),
        headline = prefs.getString(KEY_HEADLINE, "").orEmpty(),
        position = prefs.getString(KEY_POSITION, "").orEmpty(),
        voiceMarkdown = prefs.getString(KEY_VOICE, "").orEmpty(),
        llmBaseUrl = prefs.getString(KEY_LLM_BASE_URL, LlmConfig.DEFAULT_BASE_URL) ?: LlmConfig.DEFAULT_BASE_URL,
        llmModel = prefs.getString(KEY_LLM_MODEL, LlmConfig.DEFAULT_MODEL) ?: LlmConfig.DEFAULT_MODEL,
        hasLlmApiKey = !secrets.get(SECRET_LLM_KEY).isNullOrBlank(),
        saveTokens = prefs.getBoolean(KEY_TOKEN_SAVING, true),
        linkedInClientId = prefs.getString(KEY_LINKEDIN_CLIENT_ID, "").orEmpty(),
        linkedInRedirectUri = prefs.getString(KEY_LINKEDIN_REDIRECT_URI, "").orEmpty(),
        hasLinkedInSecret = !secrets.get(SECRET_LINKEDIN_SECRET).isNullOrBlank(),
        linkedInName = prefs.getString(KEY_LINKEDIN_NAME, "").orEmpty(),
        linkedInEmail = prefs.getString(KEY_LINKEDIN_EMAIL, "").orEmpty(),
        linkedInSubject = prefs.getString(KEY_LINKEDIN_SUBJECT, "").orEmpty(),
        linkedInTokenExpiresAt = prefs.getLong(KEY_LINKEDIN_EXPIRES_AT, 0L),
        hasRefreshToken = prefs.getBoolean(KEY_LINKEDIN_HAS_REFRESH, false),
        totalTokensEstimated = prefs.getLong(KEY_TOTAL_TOKENS, 0L),
        tokensByWorkflow = parseCounts(prefs.getString(KEY_TOKENS_BY_WORKFLOW, null)),
        tokensByProvider = parseCounts(prefs.getString(KEY_TOKENS_BY_PROVIDER, null)),
        weeklyReminder = prefs.getBoolean(KEY_WEEKLY_REMINDER, false),
        crashOptIn = prefs.getBoolean(KEY_CRASH_OPT_IN, false),
        crashDsn = prefs.getString(KEY_CRASH_DSN, "").orEmpty(),
        humanScores = prefs.getString(KEY_HUMAN_SCORES, null)
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .takeLast(HUMAN_SCORE_HISTORY),
    )

    private fun parseCounts(raw: String?): MutableMap<String, Long> {
        if (raw.isNullOrBlank()) return mutableMapOf()
        return runCatching {
            val obj = Json.parseToJsonElement(raw) as JsonObject
            obj.mapNotNull { (key, value) ->
                value.jsonPrimitive.longOrNull?.let { key to it }
            }.toMap().toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun encodeCounts(map: Map<String, Long>): String = buildJsonObject {
        for ((key, value) in map) put(key, value)
    }.toString()

    private fun refresh() {
        _settings.value = load()
    }

    companion object {
        private const val PREFS_NAME = "linkedin_agent_settings"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_NAME = "name"
        private const val KEY_HEADLINE = "headline"
        private const val KEY_POSITION = "position"
        private const val KEY_VOICE = "voice_md"
        private const val KEY_LLM_BASE_URL = "llm_base_url"
        private const val KEY_LLM_MODEL = "llm_model"
        private const val KEY_TOKEN_SAVING = "token_saving"
        private const val KEY_LINKEDIN_CLIENT_ID = "linkedin_client_id"
        private const val KEY_LINKEDIN_REDIRECT_URI = "linkedin_redirect_uri"
        private const val KEY_LINKEDIN_NAME = "linkedin_name"
        private const val KEY_LINKEDIN_EMAIL = "linkedin_email"
        private const val KEY_LINKEDIN_SUBJECT = "linkedin_subject"
        private const val KEY_LINKEDIN_EXPIRES_AT = "linkedin_expires_at"
        private const val KEY_LINKEDIN_HAS_REFRESH = "linkedin_has_refresh"
        private const val KEY_PENDING_OAUTH_STATE = "pending_oauth_state"
        private const val KEY_TOTAL_TOKENS = "total_tokens_estimated"
        private const val KEY_TOKENS_BY_WORKFLOW = "tokens_by_workflow"
        private const val KEY_TOKENS_BY_PROVIDER = "tokens_by_provider"
        private const val KEY_WEEKLY_REMINDER = "weekly_reminder"
        private const val KEY_CRASH_OPT_IN = "crash_opt_in"
        private const val KEY_CRASH_DSN = "crash_dsn"
        private const val KEY_HUMAN_SCORES = "human_scores"
        private const val HUMAN_SCORE_HISTORY = 30
        private const val SECRET_LLM_KEY = "llm_api_key"
        private const val SECRET_LINKEDIN_SECRET = "linkedin_client_secret"

        /** Reads only the language, before the Activity builds its base context. */
        fun readLanguage(context: Context): String = context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "en") ?: "en"

        /** Reads only the theme mode, before the Activity builds its base context. */
        fun readThemeMode(context: Context): String = context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, "system") ?: "system"

        /** Reads the crash reporting option from the crash handler, without building repositories. */
        fun readCrashReporting(context: Context): Pair<Boolean, String> {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getBoolean(KEY_CRASH_OPT_IN, false) to
                prefs.getString(KEY_CRASH_DSN, "").orEmpty()
        }

        fun readWeeklyReminder(context: Context): Boolean = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WEEKLY_REMINDER, false)
    }
}
