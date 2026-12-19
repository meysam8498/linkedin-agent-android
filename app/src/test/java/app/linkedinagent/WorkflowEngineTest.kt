package app.linkedinagent

import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.workflow.UserContext
import app.linkedinagent.workflow.WorkflowEngine
import app.linkedinagent.workflow.WorkflowId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowEngineTest {

    private val config = LlmConfig(apiKey = "test-key")
    private val context = UserContext(
        name = "Sara",
        headline = "Growth for B2B agencies",
        position = "Head of Growth",
    )

    private class FakeLlm(var answer: String) : LlmClient {
        var calls = 0
        var lastSystem = ""
        var lastUser = ""

        override suspend fun complete(system: String, user: String, config: LlmConfig): String {
            calls++
            lastSystem = system
            lastUser = user
            return answer
        }
    }

    @Test
    fun `draft blocks are cleaned and scored before the user sees them`() = runBlocking {
        val llm = FakeLlm(
            """{"summary":"2 comments","blocks":[{"label":"Tried it","body":"We tried this \u2014 it worked.","draft":true}],"footer":""}""",
        )
        val engine = WorkflowEngine(llm)
        val output = engine.run(
            workflow = WorkflowId.COMMENT,
            inputs = mapOf("post" to "A post about hiring"),
            context = context,
            config = config,
        )
        val block = output.blocks.single()
        val humanized = block.humanized
        assertNotNull(humanized)
        assertTrue(block.displayBody.contains("We tried this, it worked."))
        assertEquals(1, humanized!!.report.emDashes)
        assertTrue(humanized.after.overall >= 0)
        assertEquals(1, llm.calls)
        assertTrue(llm.lastSystem.contains("Growth for B2B agencies"))
        assertTrue(llm.lastUser.contains("A post about hiring"))
    }

    @Test
    fun `analysis blocks are not changed`() = runBlocking {
        val llm = FakeLlm(
            """{"summary":"","blocks":[{"label":"Score","body":"headline 5/15 \u2014 job title only","draft":false}]}""",
        )
        val engine = WorkflowEngine(llm)
        val output = engine.run(
            WorkflowId.PROFILE,
            mapOf("headline" to "Engineer", "about" to "", "current_role" to "Dev"),
            context,
            config,
        )
        val block = output.blocks.single()
        assertNull(block.humanized)
        assertTrue(block.displayBody.contains("\u2014"))
    }

    @Test
    fun `the humanizer workflow never calls the network`() = runBlocking {
        val llm = FakeLlm("SHOULD NOT BE USED")
        val engine = WorkflowEngine(llm)
        val output = engine.run(
            WorkflowId.HUMAN,
            mapOf("text" to "We leverage \u201Cseamless\u201D tools \u2014 daily."),
            context,
            LlmConfig(),
        )
        assertEquals(0, llm.calls)
        val block = output.blocks.single()
        assertNotNull(block.humanized)
        assertTrue(block.displayBody.contains("\"clean\"") || block.displayBody.contains("use"))
    }

    @Test
    fun `the hooks call returns hook lines and leaves them unhumanized`() = runBlocking {
        val llm = FakeLlm(
            """{"summary":"HOOKS","blocks":[{"label":"#17 Time Anchor","body":"Writing a week of posts used to take me 5 hours.","draft":false}],"footer":"I'd use this one."}""",
        )
        val engine = WorkflowEngine(llm)
        val output = engine.run(
            WorkflowId.POST,
            mapOf("idea" to "I batch posts on Sundays"),
            context,
            config,
        )
        assertEquals("HOOKS", output.summary)
        assertNull(output.blocks.single().humanized)
        assertTrue(llm.lastSystem.contains("Do only step 3"))
    }

    @Test
    fun `writing the post uses the picked hook and humanizes the draft`() = runBlocking {
        val llm = FakeLlm(
            """{"summary":"","blocks":[{"label":"#17 Time Anchor","body":"Writing a week of posts used to take 5 hours \u2014 now 20 minutes.","draft":true}]}""",
        )
        val engine = WorkflowEngine(llm)
        val output = engine.writePost(
            idea = "I batch posts on Sundays",
            hookLabel = "#17 Time Anchor",
            hookLine = "Writing a week of posts used to take me 5 hours.",
            context = context,
            config = config,
        )
        val block = output.blocks.single()
        assertTrue(llm.lastUser.contains("#17 Time Anchor"))
        assertTrue(block.displayBody.contains(", now 20 minutes."))
        assertNotNull(block.humanized)
    }

    @Test
    fun `prompts are compacted before sending when token saving is on`() = runBlocking {
        val llm = FakeLlm("""{"summary":"","blocks":[]}""")
        val engine = WorkflowEngine(llm)
        engine.run(
            WorkflowId.COMMENT,
            mapOf(
                "post" to "Their post   with   spaces.\n\n\n\nTheir post   with   spaces.\n\u200BSecond line.",
            ),
            context,
            config,
        )
        assertEquals(1, Regex("Their post with spaces\\.").findAll(llm.lastUser).count())
        assertFalse(llm.lastUser.contains("\u200B"))
        assertTrue(llm.lastUser.contains("Second line."))
        assertFalse(llm.lastSystem.contains("  "))
    }

    @Test
    fun `prompts are left untouched when token saving is off`() = runBlocking {
        val llm = FakeLlm("""{"summary":"","blocks":[]}""")
        val engine = WorkflowEngine(llm)
        engine.run(
            WorkflowId.COMMENT,
            mapOf("post" to "Keep   three spaces.\n\n\n\nNext."),
            context,
            config.copy(saveTokens = false),
        )
        assertTrue(llm.lastUser.contains("Keep   three spaces."))
    }

    @Test
    fun `a voice file is built from the user's own posts`() = runBlocking {
        val llm = FakeLlm("# My LinkedIn voice\n\n## Me\n- Growth lead")
        val engine = WorkflowEngine(llm)
        val voice = engine.generateVoiceFile(
            posts = listOf("Post one", "Post two"),
            context = context,
            config = config,
        )
        assertTrue(voice.startsWith("# My LinkedIn voice"))
        assertTrue(llm.lastSystem.contains("voice.md") || llm.lastSystem.contains("voice file"))
        assertTrue(llm.lastUser.contains("POST 1"))
        assertTrue(llm.lastUser.contains("Post two"))
    }
}
