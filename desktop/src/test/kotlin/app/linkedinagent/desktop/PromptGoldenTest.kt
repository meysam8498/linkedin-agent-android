package app.linkedinagent.desktop

import app.linkedinagent.workflow.PromptBuilder
import app.linkedinagent.workflow.UserContext
import app.linkedinagent.workflow.WorkflowId
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Golden snapshot tests for the prompts sent to the model. A change in a skill file, the
 * profile context block or the JSON contract shows up as a readable diff.
 * Run with UPDATE_GOLDEN=1 (gradlew :desktop:test --tests '*PromptGoldenTest*') to rewrite them.
 */
class PromptGoldenTest {

    private val context = UserContext(
        name = "Sara",
        headline = "Growth for B2B agencies",
        position = "Head of Growth at Northwind",
        voiceMarkdown = "## My posts\nShort lines. Real numbers.\n\n## Notes for the skills\n- Use short sentences\n- No exclamation marks",
        contentLanguage = "English",
        recentLog = "2026-12-01 POST #17 Time Anchor The Sunday batch",
    )

    private val prompts = PromptBuilder()

    private fun snapshot(name: String, content: String) {
        val dir = File("src/test/resources/prompt-golden")
        val file = File(dir, "$name.txt")
        val update = System.getenv("UPDATE_GOLDEN") == "1" || System.getProperty("updateGolden") == "1"
        if (update) {
            dir.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            return
        }
        assertTrue("Missing golden file ${file.path}. Run with UPDATE_GOLDEN=1.", file.exists())
        val expected = file.readText(Charsets.UTF_8).replace("\r\n", "\n")
        val actual = content.replace("\r\n", "\n")
        if (expected != actual) {
            val firstDiff = expected.lineSequence().zip(actual.lineSequence())
                .indexOfFirst { (a, b) -> a != b }
            throw AssertionError("Prompt snapshot $name changed at line ${firstDiff + 1}.\nSee $file")
        }
    }

    @Test
    fun `prompts for every workflow match the golden snapshots`() {
        for (workflow in WorkflowId.entries) {
            if (workflow.local) continue
            val inputs = workflow.fields.associate { field ->
                field.key to "Sample value for ${field.key}"
            }
            val labelled = workflow.fields.mapNotNull { field ->
                val value = inputs[field.key].orEmpty().trim()
                if (value.isEmpty()) null else field.promptLabel to value
            }.toMap()
            val name = workflow.name.lowercase()
            snapshot("${name}_system", prompts.systemPrompt(workflow, context))
            snapshot("${name}_user", prompts.userPrompt(labelled))
        }
        snapshot("post_hooks_system", prompts.hooksSystemPrompt(context))
        snapshot("post_write_system", prompts.writePostSystemPrompt(context))
        snapshot("post_write_user", prompts.userPrompt(
            mapOf("The idea and the true thing behind it" to "I batch posts on Sundays"),
            mapOf(
                "The hook the user picked" to "#17 Time Anchor: Writing a week of posts used to take 5 hours.",
                "Reminder" to "Use only the user's real detail. If a number is missing, write [your number] and name it in the footer.",
            ),
        ))
    }
}
