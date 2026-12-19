package app.linkedinagent

import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmPresetsTest {

    @Test
    fun `has keyed and keyless presets with https urls and models`() {
        assertEquals(6, LlmPresets.FREE.size)
        assertEquals(3, LlmPresets.KEYED.size)
        assertEquals(3, LlmPresets.KEYLESS.size)
        assertTrue(LlmPresets.KEYED.none { it.keyless })
        assertTrue(LlmPresets.KEYLESS.all { it.keyless })
        for (preset in LlmPresets.FREE) {
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.baseUrl.startsWith("https://"))
            assertFalse(preset.baseUrl.endsWith("/"))
            assertTrue(preset.model.isNotBlank())
            assertTrue(preset.keyPage.isNotBlank())
        }
    }

    @Test
    fun `keyed presets need a key and keyless presets work without one`() {
        for (preset in LlmPresets.KEYED) {
            val config = LlmConfig(
                baseUrl = preset.baseUrl,
                model = preset.model,
                apiKey = "",
                requiresKey = !preset.keyless,
            )
            assertFalse(config.isUsable)
            assertTrue(config.copy(apiKey = "test-key").isUsable)
            assertTrue(config.completionsUrl.endsWith("/chat/completions"))
        }
        for (preset in LlmPresets.KEYLESS) {
            assertTrue(LlmPresets.isKeyless(preset.baseUrl))
            val config = LlmConfig(
                baseUrl = preset.baseUrl,
                model = preset.model,
                apiKey = "",
                requiresKey = !preset.keyless,
            )
            assertTrue(config.isUsable)
            assertTrue(config.completionsUrl.endsWith("/chat/completions"))
        }
        assertFalse(LlmPresets.isKeyless("https://api.openai.com/v1"))
    }

    @Test
    fun `preset urls are distinct and none keeps the paid default`() {
        val urls = LlmPresets.FREE.map { it.baseUrl }
        assertEquals(urls.size, urls.toSet().size)
        assertFalse(LlmConfig.DEFAULT_BASE_URL in urls)
    }
}
