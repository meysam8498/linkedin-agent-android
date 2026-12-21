package app.linkedinagent.desktop

import app.linkedinagent.R
import app.linkedinagent.data.BackupCrypto
import app.linkedinagent.data.FileSecretStore
import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopAppTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeLlm(private val answer: String) : LlmClient {
        var calls = 0
        override suspend fun complete(system: String, user: String, config: LlmConfig): String {
            calls++
            return answer
        }
    }

    @Test
    fun `settings are saved to disk and read again`() {
        val dir = temp.newFolder("settings")
        val repo = SettingsRepository(dir, FileSecretStore(File(dir, "secrets.json")))
        repo.updateProfile("Sara", "Growth for B2B agencies", "Head of Growth")
        repo.setLanguage("fr")
        repo.setThemeMode("dark")
        repo.setVoice("# Voice")
        repo.setTokenSaving(false)
        repo.saveLlmConfig("api.groq.com/openai/v1", "openai/gpt-oss-120b", "secret-key-123")
        repo.addTokens(120, "COMMENT", "Groq")
        repo.addTokens(80, "COMMENT", "Groq")
        repo.setPendingOAuthState("state-1")

        val again = SettingsRepository(dir, FileSecretStore(File(dir, "secrets.json")))
        val value = again.settings.value
        assertEquals("Sara", value.name)
        assertEquals("Growth for B2B agencies", value.headline)
        assertEquals("Head of Growth", value.position)
        assertEquals("fr", value.language)
        assertEquals("dark", value.themeMode)
        assertEquals("# Voice", value.voiceMarkdown)
        assertFalse(value.saveTokens)
        assertEquals("https://api.groq.com/openai/v1", value.llmBaseUrl)
        assertEquals("openai/gpt-oss-120b", value.llmModel)
        assertTrue(value.hasLlmApiKey)
        assertEquals("secret-key-123", again.llmApiKey())
        assertEquals(200L, value.totalTokensEstimated)
        assertEquals(200L, value.tokensByWorkflow["COMMENT"])
        assertEquals(200L, value.tokensByProvider["Groq"])
        assertEquals("state-1", again.takePendingOAuthState())
        assertNull(again.takePendingOAuthState())

        // The API key is not in the plain settings file.
        assertFalse(File(dir, "settings.json").readText().contains("secret-key-123"))

        again.resetTokens()
        assertEquals(0L, again.settings.value.totalTokensEstimated)
        assertTrue(again.settings.value.tokensByWorkflow.isEmpty())

        again.clearLlmKey()
        assertFalse(again.settings.value.hasLlmApiKey)
    }

    @Test
    fun `drafts save pin rename and clear`() {
        val dir = temp.newFolder("drafts")
        val repo = app.linkedinagent.data.DraftRepository(dir)
        val output = WorkflowOutput(
            summary = "1 draft",
            blocks = listOf(ResultBlock(label = "LEAD", body = "Hello there", draft = true)),
            footer = "note",
            raw = "{}",
        )
        repo.save(WorkflowId.POST, WorkflowDraft(inputs = mapOf("idea" to "Batch posts"), output = output))
        repo.save(WorkflowId.COMMENT, WorkflowDraft(inputs = mapOf("post" to "Their post")))

        val loaded = repo.load(WorkflowId.POST)
        assertNotNull(loaded)
        assertEquals("Batch posts", loaded!!.inputs["idea"])
        assertEquals("Hello there", loaded.output?.blocks?.single()?.body)
        assertTrue(loaded.updatedAt > 0)

        repo.setPinned(WorkflowId.COMMENT, true)
        repo.rename(WorkflowId.COMMENT, "Best comment")
        val list = repo.list()
        assertEquals(WorkflowId.COMMENT, list.first().workflow)
        assertTrue(list.first().draft.pinned)
        assertEquals("Best comment", list.first().draft.label)

        // Saving a workflow again keeps its label and pin.
        val existing = repo.load(WorkflowId.COMMENT)!!
        repo.save(WorkflowId.COMMENT, existing.copy(feedback = "shorter"))
        assertEquals("Best comment", repo.load(WorkflowId.COMMENT)?.label)
        assertTrue(repo.load(WorkflowId.COMMENT)?.pinned == true)

        repo.clear(WorkflowId.POST)
        assertNull(repo.load(WorkflowId.POST))
        repo.clearAll()
        assertTrue(repo.list().isEmpty())
    }

    @Test
    fun `post log saves edits and exports markdown`() {
        val dir = temp.newFolder("log")
        val logs = app.linkedinagent.data.LogRepository(dir)
        logs.add("POST", "#17 Time Anchor", "First line\nsecond line", now = 1_700_000_000_000)
        logs.add("CAROUSEL", "", "Carousel line", now = 1_700_100_000_000)
        val entry = logs.all().first()
        assertEquals("First line", entry.firstLine)
        assertTrue(logs.markdown().contains("Post log"))
        assertTrue(logs.markdown().contains("First line"))
        assertTrue(logs.csv().startsWith("date,workflow,hook,first_line"))

        logs.updateAt(0, "POST", "#3", "Changed line")
        assertEquals("Changed line", logs.all().first().firstLine)
        logs.deleteAt(1)
        assertEquals(1, logs.all().size)

        val again = app.linkedinagent.data.LogRepository(dir)
        assertEquals(1, again.all().size)
        assertEquals("Changed line", again.all().first().firstLine)

        assertTrue(again.recentForPrompt(now = 1_700_000_000_000 + 1000, days = 14).contains("Changed line"))
        assertTrue(again.recentForPrompt(now = 1_700_000_000_000 + 40L * 24 * 3600 * 1000, days = 14).isEmpty())
    }

    @Test
    fun `backup restore round trip with encryption and without secrets`() {
        val dir = temp.newFolder("backup")
        val secrets = FileSecretStore(File(dir, "secrets.json"))
        val settings = SettingsRepository(dir, secrets)
        val logs = app.linkedinagent.data.LogRepository(dir)
        val drafts = app.linkedinagent.data.DraftRepository(dir)
        val backup = app.linkedinagent.data.BackupRepository(settings, logs, drafts)

        settings.updateProfile("Omid", "I help teams ship", "Engineer")
        settings.setLanguage("es")
        settings.setVoice("# Voice file")
        settings.saveLlmConfig("https://api.openai.com/v1", "gpt-4o-mini", "top-secret-key")
        settings.saveLinkedInConfig("client-id", "https://example.com/cb", "linkedin-secret")
        logs.add("POST", "hook", "My first line", now = 1_700_000_000_000)
        drafts.save(WorkflowId.PLAN, WorkflowDraft(inputs = mapOf("offer" to "Course"), pinned = true))

        val plain = backup.exportJson(now = 1_700_000_000_000)
        assertFalse(plain.contains("top-secret-key"))
        assertFalse(plain.contains("linkedin-secret"))
        assertTrue(plain.contains("linkedin-agent-android"))

        val encrypted = backup.exportJson(password = "pw-123")
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        val preview = backup.previewJson(encrypted, "pw-123")
        assertEquals("Omid", preview.name)
        assertEquals(1, preview.logCount)
        assertEquals(1, preview.draftCount)
        assertTrue(preview.encrypted)

        // A different data folder restores the same data.
        val dir2 = temp.newFolder("restored")
        val settings2 = SettingsRepository(dir2, FileSecretStore(File(dir2, "secrets.json")))
        val logs2 = app.linkedinagent.data.LogRepository(dir2)
        val drafts2 = app.linkedinagent.data.DraftRepository(dir2)
        val backup2 = app.linkedinagent.data.BackupRepository(settings2, logs2, drafts2)
        backup2.importJson(encrypted, "pw-123")

        assertEquals("Omid", settings2.settings.value.name)
        assertEquals("es", settings2.settings.value.language)
        assertEquals("# Voice file", settings2.settings.value.voiceMarkdown)
        assertFalse(settings2.settings.value.hasLlmApiKey)
        assertEquals("My first line", logs2.all().single().firstLine)
        assertEquals("Course", drafts2.load(WorkflowId.PLAN)?.inputs?.get("offer"))
        assertTrue(drafts2.load(WorkflowId.PLAN)?.pinned == true)

        val failed = runCatching { backup2.previewJson(encrypted, "wrong") }
        assertTrue(failed.isFailure)
    }

    @Test
    fun `all five languages load and have every key`() {
        val english = Strings.english()
        val baseCount = R.names.size
        assertTrue(baseCount > 300)
        for (language in Strings.LANGUAGES) {
            val strings = Strings(language)
            var found = 0
            for (key in R.names.values) {
                if (strings.raw(key) != null) found++
            }
            assertEquals("Missing keys in $language", baseCount, found)
        }
        assertEquals("LinkedIn Agent", english.t(R.string.home_title))
        assertEquals("Settings", english.t(R.string.settings_title))
        assertTrue(Strings("ar").t(R.string.home_title).isNotBlank())
        assertTrue(Strings("fa").t(R.string.home_log).isNotBlank())
        assertEquals("Uso de tokens", Strings("es").t(R.string.settings_token_usage_section))
        assertEquals("Réglages", Strings("fr").t(R.string.settings_title))
        assertEquals("الإعدادات", Strings("ar").t(R.string.settings_title))
        // Placeholders are formatted, not shown raw.
        val line = english.f(R.string.workflow_chars, 42)
        assertTrue(line.contains("42"))
        // Escaped apostrophes show as plain text.
        assertTrue(english.t(R.string.onboarding_subtitle).contains("LinkedIn's"))
    }

    @Test
    fun `workflow controller validates inputs and runs the local humanizer`() = runBlocking {
        val container = DesktopContainer(temp.newFolder("wf-local"), llmOverride = FakeLlm("unused"))
        val controller = WorkflowController(container, WorkflowId.HUMAN)
        controller.run()
        assertTrue(controller.state.value.error!!.contains("Fill in"))

        controller.setInput("text", "We leverage \u201Cseamless\u201D tools \u2014 daily.")
        controller.run()
        controller.awaitIdle()
        val state = controller.state.value
        assertNull(state.error)
        assertFalse(state.busy)
        val block = state.output?.blocks?.single()
        assertNotNull(block)
        assertNotNull(block?.humanized)
        assertTrue(block!!.displayBody.contains("use"))
        // Draft saved on disk.
        assertNotNull(container.drafts.load(WorkflowId.HUMAN))
    }

    @Test
    fun `workflow controller runs a model workflow logs a post and restores the draft`() = runBlocking {
        val answer = """{"summary":"2 comments","blocks":[{"label":"LEAD","body":"We tried this \u2014 it worked.","draft":true}],"footer":"Note"}"""
        val dir = temp.newFolder("wf-model")
        val container = DesktopContainer(dir, llmOverride = FakeLlm(answer))
        container.settings.saveLlmConfig("https://api.openai.com/v1", "gpt-4o-mini", "test-key")
        val controller = WorkflowController(container, WorkflowId.CAROUSEL)
        controller.setInput("idea", "A post about hiring")
        controller.run()
        controller.awaitIdle()
        val state = controller.state.value
        assertNull(state.error)
        val block = state.output!!.blocks.single()
        assertEquals("We tried this, it worked.", block.displayBody)
        assertTrue(container.settings.settings.value.totalTokensEstimated > 0)
        assertEquals("CAROUSEL", container.settings.settings.value.tokensByWorkflow.keys.single())

        controller.markPosted(0)
        assertEquals(1, container.logs.all().size)
        assertTrue(0 in controller.state.value.loggedIndices)

        // A new controller restores inputs, result and logged state from the draft.
        val reopened = WorkflowController(container, WorkflowId.CAROUSEL)
        val restored = reopened.state.value
        assertEquals("A post about hiring", restored.inputs["idea"])
        assertNotNull(restored.output)
        assertTrue(0 in restored.loggedIndices)
        assertTrue(restored.output!!.blocks.single().displayBody.contains("We tried this, it worked."))

        reopened.clearResult()
        assertNull(reopened.state.value.output)
    }

    @Test
    fun `post workflow can choose a hook and write the post`() = runBlocking {
        val hooks = """{"summary":"HOOKS","blocks":[{"label":"#17 Time Anchor","body":"Writing a week of posts used to take me 5 hours.","draft":false}],"footer":"I'd use this one."}"""
        val post = """{"summary":"","blocks":[{"label":"#17 Time Anchor","body":"Writing a week of posts used to take 5 hours \u2014 now 20 minutes.","draft":true}]}"""
        val multi = object : LlmClient {
            var calls = 0
            override suspend fun complete(system: String, user: String, config: LlmConfig): String = error("unused")
            override suspend fun completeStream(system: String, user: String, config: LlmConfig, onDelta: (String) -> Unit): String {
                calls++
                val reply = if (calls == 1) hooks else post
                onDelta(reply)
                return reply
            }
        }
        val container = DesktopContainer(temp.newFolder("wf-post"), llmOverride = multi)
        container.settings.saveLlmConfig("https://api.openai.com/v1", "gpt-4o-mini", "test-key")
        val controller = WorkflowController(container, WorkflowId.POST)
        controller.setInput("idea", "I batch posts on Sundays")
        controller.run()
        controller.awaitIdle()
        var state = controller.state.value
        assertTrue(state.hooksVisible)
        assertEquals("HOOKS", state.output?.summary)
        assertEquals(1, multi.calls)

        val chosen = state.output!!.blocks.single()
        controller.chooseHook(chosen)
        controller.awaitIdle()
        state = controller.state.value
        assertEquals(2, multi.calls)
        assertFalse(state.hooksVisible)
        assertEquals(chosen.label, state.chosenHook?.label)
        assertTrue(state.output!!.blocks.single().displayBody.contains(", now 20 minutes."))

        controller.backToHooks()
        assertTrue(controller.state.value.hooksVisible)
        assertEquals("HOOKS", controller.state.value.output?.summary)
    }
}
