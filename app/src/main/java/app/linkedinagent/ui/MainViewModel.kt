package app.linkedinagent.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.linkedinagent.LinkedInAgentApp
import app.linkedinagent.R
import app.linkedinagent.core.UpdateChecker
import app.linkedinagent.data.AppSettings
import app.linkedinagent.data.PostLogEntry
import app.linkedinagent.linkedin.AuthFailure
import app.linkedinagent.linkedin.AuthResult
import app.linkedinagent.linkedin.LinkedInException
import app.linkedinagent.linkedin.LinkedInSession
import app.linkedinagent.net.LlmException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns settings, the LinkedIn sign-in flow and the voice file builder.
 * MVVM: the UI observes [state] and calls these methods; no network work happens in a Composable.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as LinkedInAgentApp).container
    private val settingsRepo = container.settings

    data class UiState(
        val settings: AppSettings,
        val busy: Boolean = false,
        val message: String? = null,
        val error: String? = null,
        val testing: Boolean = false,
        val testResult: String? = null,
        val linkedInNotice: String? = null,
        val linkedInChecking: Boolean = false,
        val updateAvailable: String? = null,
    )

    private val _state = MutableStateFlow(UiState(settingsRepo.settings.value))
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** The post log, for the log screen. */
    val logEntries: StateFlow<List<PostLogEntry>> get() = container.logs.entries

    private var lastHandledUri: String? = null

    init {
        viewModelScope.launch {
            settingsRepo.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        checkForUpdate()
    }

    // ------------------------------------------------------------ profile and language

    fun saveProfile(name: String, headline: String, position: String): Boolean {
        if (!validateProfile(headline, position)) return false
        settingsRepo.updateProfile(name.trim(), headline.trim(), position.trim())
        _state.update { it.copy(message = getString(R.string.settings_profile_saved), error = null) }
        return true
    }

    fun finishOnboarding(name: String, headline: String, position: String, voice: String): Boolean {
        if (!validateProfile(headline, position)) return false
        settingsRepo.finishOnboarding(name.trim(), headline.trim(), position.trim(), voice.trim())
        // Drop an earlier validation error so it does not follow the user to Home.
        _state.update { it.copy(error = null, message = null) }
        return true
    }

    fun setLanguage(language: String) {
        settingsRepo.setLanguage(language)
    }

    fun setThemeMode(mode: String) {
        settingsRepo.setThemeMode(mode)
    }

    fun resetTokens() {
        settingsRepo.resetTokens()
    }

    fun saveVoice(markdown: String) {
        settingsRepo.setVoice(markdown.trim())
        _state.update { it.copy(message = getString(R.string.common_saved), error = null) }
    }

    private fun validateProfile(headline: String, position: String): Boolean {
        if (headline.isBlank() || position.isBlank()) {
            _state.update { it.copy(error = getString(R.string.onboarding_fill_required), message = null) }
            return false
        }
        return true
    }

    // ------------------------------------------------------------ LLM settings

    fun saveLlm(baseUrl: String, model: String, apiKey: String) {
        settingsRepo.saveLlmConfig(baseUrl, model, apiKey.ifBlank { null })
        _state.update { it.copy(message = getString(R.string.common_saved), error = null, testResult = null) }
    }

    fun setTokenSaving(enabled: Boolean) {
        settingsRepo.setTokenSaving(enabled)
    }

    fun clearLlmKey() {
        settingsRepo.clearLlmKey()
        _state.update { it.copy(message = getString(R.string.common_saved), error = null, testResult = null) }
    }

    fun testLlm() {
        val config = settingsRepo.llmConfig()
        if (!config.hasValidBaseUrl) {
            _state.update { it.copy(testResult = getString(R.string.error_bad_url)) }
            return
        }
        if (!config.isUsable) {
            _state.update { it.copy(testResult = getString(R.string.settings_key_missing)) }
            return
        }
        _state.update { it.copy(testing = true, testResult = null) }
        viewModelScope.launch {
            val result = runCatching { container.engine.testConnection(config) }
            val text = result.fold(
                onSuccess = { getString(R.string.settings_test_ok) },
                onFailure = { getString(R.string.settings_test_failed, ErrorMessages.llm(uiContext(), it)) },
            )
            _state.update { it.copy(testing = false, testResult = text) }
        }
    }

    // ------------------------------------------------------------ voice file

    fun buildVoice(posts: List<String>) {
        val usable = posts.map { it.trim() }.filter { it.isNotEmpty() }
        if (usable.isEmpty()) {
            _state.update { it.copy(error = getString(R.string.onboarding_voice_need_post), message = null) }
            return
        }
        val config = settingsRepo.llmConfig()
        if (!config.isUsable) {
            _state.update { it.copy(error = getString(R.string.onboarding_voice_no_key), message = null) }
            return
        }
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            val result = runCatching {
                container.engine.generateVoiceFile(usable, container.userContext(), config)
            }
            result.onSuccess { voice ->
                settingsRepo.setVoice(voice)
                _state.update { it.copy(busy = false, message = getString(R.string.onboarding_voice_built)) }
            }.onFailure { error ->
                _state.update {
                    it.copy(busy = false, error = ErrorMessages.llm(uiContext(), error))
                }
            }
        }
    }

    // ------------------------------------------------------------ LinkedIn

    fun saveLinkedIn(clientId: String, redirectUri: String, clientSecret: String) {
        settingsRepo.saveLinkedInConfig(clientId, redirectUri, clientSecret.ifBlank { null })
        _state.update { it.copy(message = getString(R.string.common_saved), error = null) }
    }

    /** Returns the URL to open in a browser, or null after showing an error. */
    fun beginLinkedInAuth(): String? = try {
        val url = container.auth.beginAuthorization()
        _state.update { it.copy(error = null) }
        url
    } catch (error: LinkedInException) {
        _state.update {
            it.copy(
                error = if (error is LinkedInException.NotConfigured) {
                    getString(R.string.error_linkedin_config)
                } else {
                    getString(R.string.oauth_failed, error.message.orEmpty())
                },
            )
        }
        null
    }

    fun reportNoBrowser() {
        _state.update { it.copy(error = getString(R.string.error_no_browser), message = null) }
    }

    fun handleOAuthCallback(uri: String) {
        if (uri == lastHandledUri) return
        lastHandledUri = uri
        _state.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            when (val result = container.auth.completeAuthorization(uri)) {
                is AuthResult.Success -> {
                    val current = settingsRepo.settings.value
                    if (current.name.isBlank() && result.user.name.isNotBlank()) {
                        settingsRepo.updateProfile(
                            result.user.name,
                            current.headline,
                            current.position,
                        )
                    }
                    _state.update {
                        it.copy(
                            busy = false,
                            linkedInNotice = null,
                            message = getString(R.string.oauth_success, result.user.name.ifBlank { result.user.email }),
                        )
                    }
                }
                is AuthResult.Failed -> _state.update {
                    it.copy(busy = false, error = authFailureText(result))
                }
            }
        }
    }

    fun disconnectLinkedIn() {
        container.auth.disconnect()
        _state.update { it.copy(message = null, error = null, linkedInNotice = null) }
    }

    /**
     * Checks the saved LinkedIn token for real: refreshes it when needed, clears it when
     * LinkedIn rejects it, and reports whether it is valid, refresh-failed or gone.
     */
    fun refreshLinkedInStatus() {
        if (_state.value.linkedInChecking) return
        val current = settingsRepo.settings.value
        if (!current.isLinkedInConnected && container.tokens.load() == null) {
            if (_state.value.linkedInNotice != null) _state.update { it.copy(linkedInNotice = null) }
            return
        }
        _state.update { it.copy(linkedInChecking = true) }
        viewModelScope.launch {
            val session = runCatching { container.auth.checkSession() }.getOrNull()
            val notice = when (session) {
                is LinkedInSession.Valid -> if (session.refreshed) {
                    getString(R.string.linkedin_session_refreshed)
                } else {
                    null
                }
                is LinkedInSession.RefreshFailed -> getString(
                    if (session.expired) R.string.linkedin_refresh_failed_expired else R.string.linkedin_refresh_failed_valid,
                )
                is LinkedInSession.NeedsReconnect -> getString(R.string.linkedin_reconnect_needed)
                else -> null
            }
            _state.update { it.copy(linkedInChecking = false, linkedInNotice = notice) }
        }
    }

    // ------------------------------------------------------------ post log

    fun deleteLog(index: Int) {
        container.logs.deleteAt(index)
    }

    fun updateLog(index: Int, workflow: String, hook: String, firstLine: String) {
        container.logs.updateAt(index, workflow, hook, firstLine)
    }

    fun exportLog(resolver: ContentResolver, uri: Uri) {
        val done = getString(R.string.log_export_done)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = resolver.openOutputStream(uri, "wt") ?: error("cannot open file")
                    out.use { it.write(container.logs.markdown().toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                _state.update { it.copy(message = done, error = null) }
            }.onFailure { error ->
                _state.update {
                    it.copy(message = null, error = getString(R.string.log_export_failed, error.message.orEmpty()))
                }
            }
        }
    }

    fun logMarkdown(): String = container.logs.markdown()

    fun exportLogCsv(resolver: ContentResolver, uri: Uri) {
        val done = getString(R.string.log_export_done)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = resolver.openOutputStream(uri, "wt") ?: error("cannot open file")
                    out.use { it.write(container.logs.csv().toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                _state.update { it.copy(message = done, error = null) }
            }.onFailure { error ->
                _state.update {
                    it.copy(message = null, error = getString(R.string.log_export_failed, error.message.orEmpty()))
                }
            }
        }
    }

    // ------------------------------------------------------------ backup and restore

    fun exportBackup(resolver: ContentResolver, uri: Uri) {
        val done = getString(R.string.backup_export_done)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = resolver.openOutputStream(uri, "wt") ?: error("cannot open file")
                    out.use { it.write(container.backup.exportJson().toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                _state.update { it.copy(message = done, error = null) }
            }.onFailure { error ->
                _state.update {
                    it.copy(message = null, error = getString(R.string.backup_failed, error.message.orEmpty()))
                }
            }
        }
    }

    fun importBackup(resolver: ContentResolver, uri: Uri) {
        val done = getString(R.string.backup_import_done)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = resolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("cannot read file")
                    container.backup.importJson(raw)
                }
            }
            result.onSuccess {
                _state.update { it.copy(message = done, error = null) }
            }.onFailure { error ->
                _state.update {
                    it.copy(message = null, error = getString(R.string.backup_failed, error.message.orEmpty()))
                }
            }
        }
    }

    private fun authFailureText(failed: AuthResult.Failed): String = when (failed.failure) {
        AuthFailure.NOT_CONFIGURED -> getString(R.string.error_linkedin_config)
        AuthFailure.STATE_MISMATCH -> getString(R.string.oauth_state_mismatch)
        AuthFailure.CANCELLED -> getString(R.string.oauth_cancelled)
        AuthFailure.UNAUTHORIZED -> getString(R.string.error_linkedin_token)
        AuthFailure.RATE_LIMITED -> getString(R.string.error_linkedin_rate)
        AuthFailure.NETWORK -> getString(R.string.error_network)
        AuthFailure.TIMEOUT -> getString(R.string.error_timeout)
        AuthFailure.SERVER -> getString(R.string.oauth_failed, failed.detail.orEmpty())
    }

    // ------------------------------------------------------------ updates

    fun checkForUpdate() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val latest = UpdateChecker.latestTag() ?: return@launch
            val current = runCatching {
                getApplication<Application>().packageManager
                    .getPackageInfo(getApplication<Application>().packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "1.1.0" }
            if (UpdateChecker.isNewer(current, latest)) {
                _state.update { it.copy(updateAvailable = latest) }
            }
        }
    }

    fun dismissUpdate() = _state.update { it.copy(updateAvailable = null) }

    // ------------------------------------------------------------ messages

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun consumeError() = _state.update { it.copy(error = null) }

    /** Uses the saved in-app language, not the phone language, for ViewModel messages. */
    private fun uiContext(): android.content.Context =
        LocaleHelper.localized(app(), settingsRepo.settings.value.language)

    private fun getString(resId: Int, vararg args: Any): String =
        uiContext().getString(resId, *args)

    private fun app(): Application = getApplication()
}
