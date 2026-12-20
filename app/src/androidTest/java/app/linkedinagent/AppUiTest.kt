package app.linkedinagent

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.linkedinagent.data.AppSettings
import app.linkedinagent.ui.Banner
import app.linkedinagent.ui.HomeScreen
import app.linkedinagent.ui.MainViewModel
import app.linkedinagent.ui.SectionCard
import app.linkedinagent.ui.ShareScreen
import app.linkedinagent.ui.theme.LinkedInAgentTheme
import org.junit.Rule
import org.junit.Test

/** Compose UI smoke tests. Run with `./gradlew connectedDebugAndroidTest` on a device or emulator. */
class AppUiTest {

    @get:Rule
    val compose = createComposeRule()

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
}
