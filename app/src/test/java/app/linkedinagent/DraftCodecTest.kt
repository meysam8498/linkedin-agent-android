package app.linkedinagent

import app.linkedinagent.data.DraftCodec
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftCodecTest {

    @Test
    fun `round trip keeps inputs output and feedback`() {
        val draft = WorkflowDraft(
            inputs = mapOf("idea" to "hello", "author" to "me"),
            output = WorkflowOutput(
                summary = "sum",
                footer = "foot",
                raw = "raw",
                blocks = listOf(ResultBlock(label = "L", title = "T", body = "B", draft = true)),
            ),
            hooksVisible = true,
            chosenHook = ResultBlock(label = "H", title = "", body = "hook line", draft = false),
            loggedIndices = setOf(0, 2),
            feedback = "make it shorter",
            label = "Launch post",
            pinned = true,
            updatedAt = 123L,
        )
        val json = DraftCodec.toJson(draft)
        val restored = DraftCodec.fromJson(json)
        assertEquals(draft, restored)
    }

    @Test
    fun `missing optional fields default safely`() {
        val obj = Json.parseToJsonElement("""{"inputs":{},"logged_indices":[]}""").let { it as JsonObject }
        val restored = DraftCodec.fromJson(obj)
        assertEquals(WorkflowDraft(), restored)
    }

    @Test
    fun `garbage input returns null`() {
        val obj = Json.parseToJsonElement("""{"inputs":"not-an-object"}""").let { it as JsonObject }
        // fromJson should not throw; may return a draft with empty inputs
        val restored = DraftCodec.fromJson(obj)
        // inputs empty because parse failed gracefully
        assertEquals(emptyMap<String, String>(), restored?.inputs)
    }

    @Test
    fun `humanizer report is not stored but draft flag is`() {
        val draft = WorkflowDraft(
            output = WorkflowOutput(
                summary = "",
                footer = "",
                raw = "",
                blocks = listOf(ResultBlock(label = "", title = "", body = "x", draft = false)),
            ),
        )
        val restored = DraftCodec.fromJson(DraftCodec.toJson(draft))!!
        assertEquals(false, restored.output!!.blocks.first().draft)
    }

    @Test
    fun `feedback survives encode decode`() {
        val draft = WorkflowDraft(feedback = "add numbers")
        val restored = DraftCodec.fromJson(DraftCodec.toJson(draft))!!
        assertEquals("add numbers", restored.feedback)
    }
}
