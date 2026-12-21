package app.linkedinagent

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.linkedinagent.data.AppSettings
import app.linkedinagent.data.WorkflowDraft
import app.linkedinagent.ui.Banner
import app.linkedinagent.ui.DraftsScreen
import app.linkedinagent.ui.HomeScreen
import app.linkedinagent.ui.LogScreen
import app.linkedinagent.ui.MainViewModel
import app.linkedinagent.ui.SectionCard
import app.linkedinagent.ui.SettingsScreen
import app.linkedinagent.ui.ShareScreen
import app.linkedinagent.ui.WorkflowScreen
import app.linkedinagent.ui.theme.LinkedInAgentTheme
import app.linkedinagent.workflow.WorkflowId
import org.junit.Rule
import org.junit.Test

/** Compose UI smoke tests. Run with `./gradlew connectedDebugAndroidTest` on a device or emulator. */
class AppUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app: LinkedInAgentApp
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun homeShowsTitleAndWorkflows() {
        compose.setContent {
            LinkedInAgentTheme {
                HomeScreen(
                    ui = MainViewModel.UiState(AppSettings()),
                    onOpenSettings = {},
                    onOpenLog = {},
                    onOpenDrafts = {},
                    onOpenWorkflow = {},
                    onConnectLinkedIn = {},
                    onCheckLinkedIn = {},
                    onDismissMessage = {},
                    onDismissError = {},
                )
            }
        }
        compose.onNodeWithText("Workflows").assertIsDisplayed()
        compose.onNodeWithText("Post").assertIsDisplayed()
        compose.onNodeWithText("Drafts").assertIsDisplayed()
    }

    @Test
    fun shareScreenShowsSharedText() {
        compose.setContent {
            LinkedInAgentTheme {
                ShareScreen(text = "A shared post", onBack = {}, onPick = {})
            }
        }
        compose.onNodeWithText("Share to LinkedIn Agent").assertIsDisplayed()
        compose.onNodeWithText("A shared post").assertIsDisplayed()
    }

    @Test
    fun sectionAndBannerShowText() {
        compose.setContent {
            LinkedInAgentTheme {
                SectionCard(title = "Section title") {
                    Banner("Error message", error = true)
                }
            }
        }
        compose.onNodeWithText("Section title").assertIsDisplayed()
        compose.onNodeWithText("Error message").assertIsDisplayed()
    }

    @Test
    fun workflowScreenShowsInputsAndRunValidationError() {
        app.container.drafts.clear(WorkflowId.POST)
        compose.setContent {
            LinkedInAgentTheme {
                WorkflowScreen(
                    workflow = WorkflowId.POST,
                    onBack = {},
                    onOpenSettings = {},
                )
            }
        }
        compose.onNodeWithText("Post").assertIsDisplayed()
        compose.onNodeWithText("Your input").assertIsDisplayed()
        compose.onNodeWithText("Run").assertIsDisplayed()
        compose.onNodeWithText("Run").performClick()
        compose.onNodeWithText("Fill in:", substring = true).assertIsDisplayed()
    }

    @Test
    fun logScreenShowsEmptyStateAndActions() {
        app.container.logs.replaceAll(emptyList())
        val viewModel = MainViewModel(app)
        compose.setContent {
            LinkedInAgentTheme {
                LogScreen(viewModel = viewModel, onBack = {})
            }
        }
        compose.onNodeWithText("Post log").assertIsDisplayed()
        compose.onNodeWithText("Export as Markdown").assertExists()
        compose.onNodeWithText("No posts logged yet.", substring = true).assertExists()
    }

    @Test
    fun settingsScreenShowsMainSections() {
        val viewModel = MainViewModel(app)
        compose.setContent {
            LinkedInAgentTheme {
                SettingsScreen(
                    ui = MainViewModel.UiState(AppSettings()),
                    viewModel = viewModel,
                    onBack = {},
                    onLanguageChange = {},
                    onConnectLinkedIn = {},
                )
            }
        }
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Language").assertIsDisplayed()
        compose.onNodeWithText("Theme").assertExists()
        compose.onNodeWithText("Weekly plan reminder").assertExists()
        compose.onNodeWithText("Test all free providers").assertExists()
        compose.onNodeWithText("Backup and restore").assertExists()
        compose.onNodeWithText("Send crash reports").assertExists()
    }

    @Test
    fun draftsScreenShowsEmptyStateAndSearch() {
        app.container.drafts.clearAll()
        val viewModel = MainViewModel(app)
        compose.setContent {
            LinkedInAgentTheme {
                DraftsScreen(viewModel = viewModel, onBack = {}, onOpenWorkflow = {})
            }
        }
        compose.onNodeWithText("Saved drafts").assertIsDisplayed()
        compose.onNodeWithText("Search drafts").assertExists()
        compose.onNodeWithText("No saved drafts yet.").assertIsDisplayed()
    }

    @Test
    fun draftsScreenShowsSavedDraftWithActions() {
        app.container.drafts.clearAll()
        app.container.drafts.save(
            WorkflowId.POST,
            WorkflowDraft(
                inputs = mapOf("idea" to "A real launch lesson"),
                label = "Launch story",
                pinned = true,
            ),
        )
        val viewModel = MainViewModel(app)
        try {
            compose.setContent {
                LinkedInAgentTheme {
                    DraftsScreen(viewModel = viewModel, onBack = {}, onOpenWorkflow = {})
                }
            }
            compose.onNodeWithText("Launch story").assertIsDisplayed()
            compose.onNodeWithText("Pinned").assertExists()
            compose.onNodeWithText("Unpin").assertExists()
            compose.onNodeWithText("Rename").assertExists()
            compose.onNodeWithText("Delete").assertExists()
            compose.onNodeWithText("Clear all drafts").assertExists()
        } finally {
            app.container.drafts.clearAll()
        }
    }
}
