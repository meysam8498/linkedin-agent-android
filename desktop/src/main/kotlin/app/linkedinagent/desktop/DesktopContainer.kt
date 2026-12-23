package app.linkedinagent.desktop

import app.linkedinagent.data.BackupRepository
import app.linkedinagent.data.DraftRepository
import app.linkedinagent.data.LogRepository
import app.linkedinagent.data.SecretStore
import app.linkedinagent.data.SecretStores
import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.data.TokenRepository
import app.linkedinagent.linkedin.LinkedInApiClient
import app.linkedinagent.linkedin.LinkedInAuthManager
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.OpenAiCompatibleClient
import app.linkedinagent.workflow.PromptBuilder
import app.linkedinagent.workflow.UserContext
import app.linkedinagent.workflow.WorkflowEngine
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Dependency container for the desktop app. Same pieces as the Android container. */
class DesktopContainer(
    val dir: File = defaultDir(),
    llmOverride: LlmClient? = null,
) {
    private val secrets: SecretStore = SecretStores.create(File(dir, "secrets.json"))

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val settings = SettingsRepository(dir, secrets)
    val tokens = TokenRepository(secrets)
    val logs = LogRepository(dir)
    val drafts = DraftRepository(dir)
    val backup = BackupRepository(settings, logs, drafts)
    private val linkedInApi = LinkedInApiClient(http)
    val auth = LinkedInAuthManager(linkedInApi, settings, tokens)
    val engine = WorkflowEngine(
        llm = llmOverride ?: OpenAiCompatibleClient(http),
        prompts = PromptBuilder(),
        fallbackNote = { from, to -> Strings(settings.settings.value.language).f("workflow_fallback_note", from, to) },
    )

    fun userContext(): UserContext {
        val value = settings.settings.value
        return UserContext(
            name = value.name,
            headline = value.headline,
            position = value.position,
            voiceMarkdown = value.voiceMarkdown,
            contentLanguage = when (value.language) {
                "fa" -> "Persian (Farsi)"
                "es" -> "Spanish"
                "ar" -> "Arabic"
                "fr" -> "French"
                else -> "English"
            },
            recentLog = logs.recentForPrompt(),
        )
    }

    companion object {
        fun defaultDir(): File {
            val custom = System.getProperty("linkedinagent.dataDir")
            if (!custom.isNullOrBlank()) return File(custom)
            return File(System.getProperty("user.home"), ".linkedin-agent/desktop")
        }
    }
}
