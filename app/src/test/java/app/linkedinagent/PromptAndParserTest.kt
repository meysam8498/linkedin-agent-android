package app.linkedinagent

import app.linkedinagent.workflow.PromptBuilder
import app.linkedinagent.workflow.ResultParser
import app.linkedinagent.workflow.UserContext
import app.linkedinagent.workflow.WorkflowId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptAndParserTest {

    private val context = UserContext(
        name = "Sara",
        headline = "I help B2B founders turn calls into inbound leads",
        position = "Head of Growth at a 12-person agency",
        voiceMarkdown = "## Me\nShort sentences. No emoji. Direct.",
        contentLanguage = "English",
        recentLog = "2026-12-01 | POST | #17 Time Anchor | Writing a week of posts used to take me 5 hours",
    )

    private val prompts = PromptBuilder()

    @Test
    fun `post prompt carries the skill, the hooks and the profile context`() {
        val system = prompts.systemPrompt(WorkflowId.POST, context)
        assertTrue(system.contains("li-post"))
        assertTrue(system.contains("#17 Time Anchor"))
        assertTrue(system.contains(context.headline))
        assertTrue(system.contains(context.position))
        assertTrue(system.contains("voice.md"))
        assertTrue(system.contains("Short sentences"))
        assertTrue(system.contains("2026-12-01"))
        assertTrue(system.contains("\"draft\""))
        assertFalse(system.contains("w_member_social"))
    }

    @Test
    fun `profile prompt carries the rubric`() {
        val system = prompts.systemPrompt(WorkflowId.PROFILE, context)
        assertTrue(system.contains("headline (15 points)"))
        assertTrue(system.contains("reach_me"))
        assertTrue(system.contains("100 points"))
    }

    @Test
    fun `a missing voice file is stated instead of invented`() {
        val system = prompts.systemPrompt(WorkflowId.COMMENT, context.copy(voiceMarkdown = ""))
        assertTrue(system.contains("has not built a voice file yet"))
    }

    @Test
    fun `the user prompt uses the field labels and skips empty values`() {
        val prompt = prompts.userPrompt(
            mapOf("Their post text" to "A post about hiring", "Author name and role" to ""),
        )
        assertTrue(prompt.contains("Their post text"))
        assertTrue(prompt.contains("A post about hiring"))
        assertFalse(prompt.contains("Author name and role"))
    }

    @Test
    fun `hooks prompt asks for three hooks and no post`() {
        val system = prompts.hooksSystemPrompt(context)
        assertTrue(system.contains("Do only step 3"))
        assertTrue(system.contains("Do not write the post"))
    }

    @Test
    fun `parses the json contract`() {
        val raw = """
            {"summary":"1 LEAD, 1 FAN","blocks":[
              {"label":"LEAD","body":"Priya, the fix was a 10-minute video.","draft":true},
              {"label":"FAN","title":"Short thanks","body":"Thanks, Sam.","draft":false}
            ],"footer":"Post the LEAD first."}
        """.trimIndent()
        val output = ResultParser.parse(raw)
        assertEquals("1 LEAD, 1 FAN", output.summary)
        assertEquals(2, output.blocks.size)
        assertEquals("LEAD", output.blocks[0].label)
        assertTrue(output.blocks[0].draft)
        assertFalse(output.blocks[1].draft)
        assertEquals("Post the LEAD first.", output.footer)
    }

    @Test
    fun `parses json inside code fences`() {
        val raw = "```json\n{\"summary\":\"ok\",\"blocks\":[{\"label\":\"A\",\"body\":\"text\"}]}\n```"
        val output = ResultParser.parse(raw)
        assertEquals("ok", output.summary)
        assertTrue(output.blocks.single().draft)
    }

    @Test
    fun `plain text is shown instead of pretending it parsed`() {
        val output = ResultParser.parse("This is not JSON at all.")
        assertEquals(1, output.blocks.size)
        assertFalse(output.blocks.single().draft)
        assertEquals("This is not JSON at all.", output.blocks.single().body)
    }

    @Test
    fun `wrong field types fall back to raw text instead of crashing`() {
        val raw = "{\"summary\":{\"score\":1},\"blocks\":\"not a list\"}"
        val output = ResultParser.parse(raw)
        assertEquals(1, output.blocks.size)
        assertFalse(output.blocks.single().draft)
        assertEquals(raw, output.blocks.single().body)
    }

    @Test
    fun `a blank response produces no blocks`() {
        val output = ResultParser.parse("   \n  ")
        assertTrue(output.blocks.isEmpty())
        assertEquals("", output.summary)
    }
}
