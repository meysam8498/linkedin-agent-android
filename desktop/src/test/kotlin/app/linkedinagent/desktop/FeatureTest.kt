package app.linkedinagent.desktop

import app.linkedinagent.data.DpapiSecretStore
import app.linkedinagent.data.FileSecretStore
import app.linkedinagent.data.SecretStores
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmPresets
import app.linkedinagent.workflow.PlanCalendar
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class FeatureTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `local model presets need no key and stay on this computer`() {
        assertEquals(2, LlmPresets.LOCAL.size)
        for (preset in LlmPresets.LOCAL) {
            assertTrue(preset.local)
            assertTrue(preset.keyless)
            assertTrue(preset.baseUrl.startsWith("http://localhost:"))
            assertTrue(LlmPresets.isLocal(preset.baseUrl))
            assertTrue(LlmPresets.needsNoKey(preset.baseUrl))
            assertFalse(LlmPresets.isKeyless(preset.baseUrl))
            assertTrue(LlmPresets.keylessFallbacks(preset.baseUrl).isEmpty())
            val config = LlmConfig(baseUrl = preset.baseUrl, model = preset.model, requiresKey = !LlmPresets.needsNoKey(preset.baseUrl))
            assertTrue(config.isUsable)
        }
        assertEquals("Ollama", LlmPresets.providerName("http://localhost:11434/v1/"))
        // The three cloud no-key presets stay separate from local models.
        assertEquals(3, LlmPresets.KEYLESS.size)
        assertTrue(LlmPresets.KEYLESS.none { it.local })
    }

    @Test
    fun `weekly plan turns day lines into calendar events`() {
        val plan = "WEEK OF 15 DECEMBER\n\nMON  comment round only\nTUE  8:00  RESULT   #17 Time Anchor   the Sunday batch\nTHU  8:15  OPINION  #18 Unpopular     most companies\nFRI  8:30  HOW-TO   #21 Take It       the 4-line email"
        val output = WorkflowOutput(summary = "plan", blocks = listOf(ResultBlock(label = "", body = plan, draft = false)), raw = plan)
        val monday = LocalDate.of(2026, 12, 14)
        val ics = PlanCalendar.ics(output, "Sara", weekStart = monday)
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("SUMMARY:LinkedIn comment round"))
        assertTrue(ics.contains("SUMMARY:LinkedIn post: RESULT"))
        assertTrue(ics.contains("DTSTART:20261215T080000"))
        assertTrue(ics.contains("DTEND:20261215T084500"))
        assertTrue(ics.contains("DTSTART:20261217T081500"))
        assertTrue(ics.contains("DESCRIPTION:TUE  8:00  RESULT"))
        assertTrue(ics.contains("Plan for Sara"))
        assertEquals(4, ics.split("BEGIN:VEVENT").size - 1)
        assertEquals(LocalDate.of(2026, 12, 21), PlanCalendar.weekStart(LocalDate.of(2026, 12, 20)))
        assertEquals(LocalDate.of(2026, 12, 14), PlanCalendar.weekStart(LocalDate.of(2026, 12, 14)))
        // Text with no day lines gives no calendar file.
        val empty = PlanCalendar.ics(WorkflowOutput(summary = "no days here"), "Sara", weekStart = monday)
        assertEquals("", empty)
    }

    @Test
    fun `desktop carousel writes a pdf with one page per slide`() {
        val output = WorkflowOutput(
            summary = "Five ways to plan a week",
            blocks = listOf(
                ResultBlock(label = "1", title = "The cover", body = "Five ways to plan a week of posts", draft = true),
                ResultBlock(label = "2", title = "Batch on Sunday", body = "One hour on Sunday saves five hours in the week.", draft = true),
            ),
        )
        val bytes = CarouselPdf.write(output, "Sara")
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.contains("/Count 2"))
        assertTrue(text.contains("/Width 1080"))
        assertTrue(text.contains("/Height 1350"))
        assertTrue(text.contains("/Filter /DCTDecode"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertTrue(bytes.size > 10_000)
        // A failed or empty result does not pretend to be a PDF.
        val failed = runCatching { CarouselPdf.write(WorkflowOutput(), "Sara") }
        assertTrue(failed.isFailure)
    }

    @Test
    fun `secret store uses the os protection when available`() {
        val file = File(temp.newFolder("secrets"), "secrets.json")
        val store = SecretStores.create(file)
        store.put("llm_api_key", "secret-key-123")
        store.put("linkedin_client_secret", "linkedin-secret")
        assertEquals("secret-key-123", store.get("llm_api_key"))
        // A new instance reads the same values from disk.
        val again = SecretStores.create(file)
        assertEquals("linkedin-secret", again.get("linkedin_client_secret"))
        if (DpapiSecretStore.isAvailable()) {
            assertTrue(store is DpapiSecretStore)
            val raw = file.readText()
            assertFalse("The key must not be stored as plain text", raw.contains("secret-key-123"))
            assertTrue(raw.contains("dpapi"))
            again.remove("llm_api_key")
            assertEquals(null, SecretStores.create(file).get("llm_api_key"))
            assertEquals("linkedin-secret", SecretStores.create(file).get("linkedin_client_secret"))
        } else {
            assertTrue(store is FileSecretStore || store !is DpapiSecretStore)
        }
    }

    @Test
    fun `all translations are complete and not left in english`() {
        val dir = File("../app/src/main/res")
        val english = parseStrings(File(dir, "values/strings.xml"))
        assertTrue(english.size > 300)
        // Keys that are legitimately the same in every language.
        val allowedSame = setOf(
            "app_name", "home_title", "home_context_line", "common_ok",
            "onboarding_language_en", "onboarding_language_fa", "onboarding_language_es",
            "onboarding_language_ar", "onboarding_language_fr",
            "settings_redirect_uri_hint", "settings_crash_dsn_hint", "settings_token_usage_line",
        )
        for (language in listOf("fa", "es", "ar", "fr")) {
            val values = parseStrings(File(dir, "values-$language/strings.xml"))
            val missing = english.keys - values.keys
            val extra = values.keys - english.keys
            assertTrue("$language missing keys: $missing", missing.isEmpty())
            assertTrue("$language extra keys: $extra", extra.isEmpty())
            val untranslated = english.filterKeys { it !in allowedSame }
                .filter { (key, value) -> values[key] == value }
                .keys
            assertTrue("$language still in English: $untranslated", untranslated.isEmpty())
        }
    }

    private fun parseStrings(file: File): Map<String, String> {
        assertTrue("Missing ${file.path}", file.exists())
        val text = file.readText(Charsets.UTF_8)
        return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .associate { match -> match.groupValues[1] to match.groupValues[2] }
    }
}
