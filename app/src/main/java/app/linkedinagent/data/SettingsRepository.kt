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
) {
    val isLinkedInConnected: Boolean get() = linkedInSubject.isNotBlank()
    val hasVoice: Boolean get() = voiceMarkdown.isNotBlank()
    val llmKeyless: Boolean get() = LlmPresets.isKeyless(llmBaseUrl)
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

    fun addTokens(count: Int) {
        if (count <= 0) return
        val current = prefs.getLong(KEY_TOTAL_TOKENS, 0L)
        prefs.edit().putLong(KEY_TOTAL_TOKENS, current + count).apply()
        refresh()
    }

    fun resetTokens() {
        prefs.edit().putLong(KEY_TOTAL_TOKENS, 0L).apply()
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
            .putString(KEY_LANGUAGE, if (language in setOf("fa", "es")) language else "en")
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
        requiresKey = !LlmPresets.isKeyless(_settings.value.llmBaseUrl),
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
    )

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
    }
}
