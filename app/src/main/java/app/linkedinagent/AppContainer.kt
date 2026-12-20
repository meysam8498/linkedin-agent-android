package app.linkedinagent

import android.content.Context
import app.linkedinagent.data.BackupRepository
import app.linkedinagent.data.DraftRepository
import app.linkedinagent.data.KeystoreSecretStore
import app.linkedinagent.data.LogRepository
import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.data.TokenRepository
import app.linkedinagent.linkedin.LinkedInApiClient
import app.linkedinagent.linkedin.LinkedInAuthManager
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.OpenAiCompatibleClient
import app.linkedinagent.ui.LocaleHelper
import app.linkedinagent.workflow.PromptBuilder
import app.linkedinagent.workflow.UserContext
import app.linkedinagent.workflow.WorkflowEngine
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container. One instance per process, no DI framework needed.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val settings = SettingsRepository(appContext, KeystoreSecretStore(appContext))
    val tokens = TokenRepository(KeystoreSecretStore(appContext))
    val logs = LogRepository(appContext)
    val drafts = DraftRepository(appContext)
    val backup = BackupRepository(settings, logs, drafts)
    private val llm: LlmClient = OpenAiCompatibleClient(http)
    private val linkedInApi = LinkedInApiClient(http)
    val auth = LinkedInAuthManager(linkedInApi, settings, tokens)
    val engine = WorkflowEngine(
        llm = llm,
        prompts = PromptBuilder(),
        fallbackNote = { from, to ->
            val context = LocaleHelper.localized(appContext, settings.settings.value.language)
            context.getString(R.string.workflow_fallback_note, from, to)
        },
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
}
