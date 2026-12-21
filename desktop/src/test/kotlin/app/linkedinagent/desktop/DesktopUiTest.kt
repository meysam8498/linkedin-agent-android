package app.linkedinagent.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.net.LlmClient
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalTestApi::class)
class DesktopUiTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class OfflineLlm : LlmClient {
        override suspend fun complete(system: String, user: String, config: LlmConfig): String =
            error("The UI tests must not call the network")
    }

    @Test
    fun `home lists workflows and humanizer validates an empty input`() = runComposeUiTest {
        val container = DesktopContainer(temp.newFolder("ui-home"), llmOverride = OfflineLlm())
        setContent { DesktopApp(container) }

        onNodeWithText("Workflows").assertExists()
        for (workflow in WorkflowId.entries) {
            onAllNodesWithText(Strings.english().t(workflow.nameRes)).assertCountEquals(1)
        }

        onNodeWithText("Humanizer").performScrollTo().performClick()
        onNodeWithText("Your input").assertExists()
        onNodeWithText("Run").performClick()
        onAllNodesWithText("Fill in:", substring = true).onFirst().assertExists()
    }

    @Test
    fun `humanizer workflow cleans text on the desktop ui`() = runComposeUiTest {
        val container = DesktopContainer(temp.newFolder("ui-human"), llmOverride = OfflineLlm())
        setContent { DesktopApp(container) }

        onNodeWithText("Humanizer").performScrollTo().performClick()
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("We leverage \u201Cseamless\u201D tools \u2014 daily.")
        onNodeWithText("Run").performClick()

        waitUntil(timeoutMillis = 10_000) {
            onAllNodesWithText("We use", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // The result is shown cleaned, and the saved draft rebuilds the same cleaned text.
        val draft = container.drafts.load(WorkflowId.HUMAN)
        val restored = container.engine.restoreDrafts(draft!!.output!!)
        assertEquals("We use \"clean\" tools, daily.", restored.blocks.single().displayBody)
    }

    @Test
    fun `settings switches language and shows sections`() = runComposeUiTest {
        val container = DesktopContainer(temp.newFolder("ui-settings"), llmOverride = OfflineLlm())
        setContent { DesktopApp(container) }

        onAllNodesWithText("Settings").onFirst().performClick()
        onNodeWithText("Theme").assertExists()
        onNodeWithText("LLM API").assertExists()
        onNodeWithText("Français").performClick()
        assertEquals("fr", container.settings.settings.value.language)
        // The title changes to French after the language switch.
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("Réglages").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun `drafts and log screens show saved items`() = runComposeUiTest {
        val container = DesktopContainer(temp.newFolder("ui-list"), llmOverride = OfflineLlm())
        container.drafts.save(
            WorkflowId.PLAN,
            WorkflowDraft(
                inputs = mapOf("offer" to "Course"),
                output = WorkflowOutput(summary = "", blocks = listOf(
                    app.linkedinagent.workflow.ResultBlock(label = "Day 1", body = "Plan body", draft = true),
                )),
                label = "My weekly plan",
                pinned = true,
            ),
        )
        container.logs.add("POST", "#17 Time Anchor", "Logged first line", now = 1_700_000_000_000)
        setContent { DesktopApp(container) }

        onAllNodesWithText("Drafts").onFirst().performClick()
        onNodeWithText("Saved drafts").assertExists()
        onNodeWithText("My weekly plan").assertExists()
        onNodeWithText("Pinned").assertExists()
        onNodeWithText("Plan body").assertExists()

        onAllNodesWithText("Post log").onFirst().performClick()
        onNodeWithText("#17 Time Anchor").assertExists()
        onNodeWithText("Logged first line").assertExists()
    }
}
