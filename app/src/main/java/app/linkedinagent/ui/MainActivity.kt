package app.linkedinagent.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.ui.theme.LinkedInAgentTheme

class MainActivity : ComponentActivity() {

    private var authUri by mutableStateOf<String?>(null)
    private var sharedText by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(
            LocaleHelper.wrap(newBase, SettingsRepository.readLanguage(newBase)),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        authUri = intent?.dataString?.takeIf { it.startsWith("linkedinagent://") }
        sharedText = extractSharedText(intent)

        setContent {
            val vm: MainViewModel = viewModel()
            val ui by vm.state.collectAsStateWithLifecycle()
            val language = ui.settings.language
            val isRtl = language == "fa" || language == "ar"
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            // The saved language is applied in attachBaseContext; recreate when the user changes it.
            LaunchedEffect(language) {
                if (LocaleHelper.currentLanguage(this@MainActivity) != language) {
                    recreate()
                }
            }

            LaunchedEffect(authUri) {
                val uri = authUri
                if (uri != null) {
                    authUri = null
                    vm.handleOAuthCallback(uri)
                }
            }

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (ui.settings.themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                LinkedInAgentTheme(darkTheme = darkTheme) {
                    AppRoot(
                        viewModel = vm,
                        ui = ui,
                        onLanguageChange = vm::setLanguage,
                        sharedText = sharedText,
                        onSharedTextConsumed = { sharedText = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authUri = intent.dataString?.takeIf { it.startsWith("linkedinagent://") }
        sharedText = extractSharedText(intent)
    }

    private fun extractSharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("text/") != true) return null
        return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
    }
}

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_LOG = "log"
private const val ROUTE_DRAFTS = "drafts"
private const val ROUTE_SHARE = "share"
private const val ROUTE_WORKFLOW_PREFIX = "workflow:"

@androidx.compose.runtime.Composable
private fun AppRoot(
    viewModel: MainViewModel,
    ui: MainViewModel.UiState,
    onLanguageChange: (String) -> Unit,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
) {
    val context = LocalContext.current
    // Kept as a saved string so rotation, dark-mode changes and language changes keep the screen.
    var route by rememberSaveable {
        mutableStateOf(if (ui.settings.onboardingDone) ROUTE_HOME else ROUTE_ONBOARDING)
    }
    // Where Back from Settings goes: the screen that opened Settings.
    val defaultBackTarget = if (ui.settings.onboardingDone) ROUTE_HOME else ROUTE_ONBOARDING
    var settingsOrigin by rememberSaveable { mutableStateOf(defaultBackTarget) }
    var shareBody by rememberSaveable { mutableStateOf("") }
    var pendingSharedText by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            shareBody = sharedText
            pendingSharedText = null
            route = ROUTE_SHARE
            onSharedTextConsumed()
        }
    }

    val connectLinkedIn: () -> Unit = {
        val url = viewModel.beginLinkedInAuth()
        if (url != null) {
            val opened = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.isSuccess
            if (!opened) viewModel.reportNoBrowser()
        }
    }

    BackHandler(enabled = route != ROUTE_HOME && route != ROUTE_ONBOARDING) {
        route = if (route == ROUTE_SETTINGS) settingsOrigin else ROUTE_HOME
    }

    val openSettings: () -> Unit = {
        settingsOrigin = route
        route = ROUTE_SETTINGS
    }

    when {
        route == ROUTE_ONBOARDING -> OnboardingScreen(
            ui = ui,
            viewModel = viewModel,
            onLanguageChange = onLanguageChange,
            onConnected = connectLinkedIn,
            onOpenSettings = openSettings,
            onDone = { route = ROUTE_HOME },
        )
        route == ROUTE_HOME -> HomeScreen(
            ui = ui,
            onOpenSettings = openSettings,
            onOpenLog = { route = ROUTE_LOG },
            onOpenDrafts = { route = ROUTE_DRAFTS },
            onOpenWorkflow = { workflow -> route = ROUTE_WORKFLOW_PREFIX + workflow.name },
            onConnectLinkedIn = connectLinkedIn,
            onCheckLinkedIn = viewModel::refreshLinkedInStatus,
            onDismissMessage = viewModel::consumeMessage,
            onDismissError = viewModel::consumeError,
        )
        route == ROUTE_SETTINGS -> SettingsScreen(
            ui = ui,
            viewModel = viewModel,
            onBack = { route = settingsOrigin },
            onLanguageChange = onLanguageChange,
            onConnectLinkedIn = connectLinkedIn,
        )
        route == ROUTE_LOG -> LogScreen(
            viewModel = viewModel,
            onBack = { route = ROUTE_HOME },
        )
        route == ROUTE_DRAFTS -> DraftsScreen(
            viewModel = viewModel,
            onBack = { route = ROUTE_HOME },
            onOpenWorkflow = { workflow ->
                pendingSharedText = null
                route = ROUTE_WORKFLOW_PREFIX + workflow.name
            },
        )
        route == ROUTE_SHARE -> ShareScreen(
            text = shareBody,
            onBack = {
                pendingSharedText = null
                route = ROUTE_HOME
            },
            onPick = { workflow ->
                pendingSharedText = shareBody
                route = ROUTE_WORKFLOW_PREFIX + workflow.name
            },
        )
        else -> {
            val workflow = app.linkedinagent.workflow.WorkflowId.fromKey(
                route.removePrefix(ROUTE_WORKFLOW_PREFIX),
            )
            if (workflow != null) {
                WorkflowScreen(
                    workflow = workflow,
                    onBack = { route = ROUTE_HOME },
                    onOpenSettings = openSettings,
                    sharedText = pendingSharedText,
                    onSharedTextConsumed = { pendingSharedText = null },
                )
            } else {
                route = ROUTE_HOME
            }
        }
    }
}
