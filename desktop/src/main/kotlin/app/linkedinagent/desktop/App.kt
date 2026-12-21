package app.linkedinagent.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.workflow.WorkflowId
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

sealed interface Screen {
    data object Home : Screen
    data object Drafts : Screen
    data object Log : Screen
    data object Settings : Screen
    data class Workflow(val workflow: WorkflowId) : Screen
}

@Composable
fun DesktopApp(container: DesktopContainer) {
    val settings by container.settings.settings.collectAsState()
    val strings = remember(settings.language) { Strings(settings.language) }
    val darkTheme = when (settings.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val direction = if (settings.language == "fa" || settings.language == "ar") {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    CompositionLocalProvider(LocalStrings provides strings, LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
            var screen by remember { mutableStateOf<Screen>(Screen.Home) }
            Surface(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavColumn(
                        strings = strings,
                        current = screen,
                        onPick = { screen = it },
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (val current = screen) {
                            Screen.Home -> HomeScreen(
                                container = container,
                                onOpenWorkflow = { screen = Screen.Workflow(it) },
                                onOpenSettings = { screen = Screen.Settings },
                                onOpenLog = { screen = Screen.Log },
                                onOpenDrafts = { screen = Screen.Drafts },
                            )
                            Screen.Drafts -> DraftsScreen(
                                container = container,
                                onOpen = { screen = Screen.Workflow(it) },
                                onBack = { screen = Screen.Home },
                            )
                            Screen.Log -> LogScreen(
                                container = container,
                                onBack = { screen = Screen.Home },
                            )
                            Screen.Settings -> SettingsScreen(
                                container = container,
                                onBack = { screen = Screen.Home },
                            )
                            is Screen.Workflow -> WorkflowPanel(
                                container = container,
                                workflow = current.workflow,
                                onBack = { screen = Screen.Home },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavColumn(strings: Strings, current: Screen, onPick: (Screen) -> Unit) {
    val items = listOf(
        Triple(Screen.Home, R.string.home_title, current == Screen.Home),
        Triple(Screen.Log, R.string.home_log, current == Screen.Log),
        Triple(Screen.Drafts, R.string.home_drafts, current == Screen.Drafts),
        Triple(Screen.Settings, R.string.settings_title, current == Screen.Settings),
    )
    Column(
        modifier = Modifier
            .width(210.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(16.dp),
    ) {
        Text(
            text = strings.t(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(16.dp))
        for ((target, label, selected) in items) {
            TextButton(
                onClick = { onPick(target) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = strings.t(label),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun PageColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        content()
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun InfoCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(14.dp)) { content() }
    }
}

@Composable
private fun HomeScreen(
    container: DesktopContainer,
    onOpenWorkflow: (WorkflowId) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenDrafts: () -> Unit,
) {
    val strings = LocalStrings.current
    val settings by container.settings.settings.collectAsState()
    PageColumn {
        Text(strings.t(R.string.home_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(strings.t(R.string.home_subtitle), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        InfoCard {
            Text(strings.t(R.string.home_context_title), fontWeight = FontWeight.Bold)
            if (settings.hasProfileContext) {
                Text(strings.f(R.string.home_context_line, settings.headline, settings.position))
            } else {
                Text(strings.t(R.string.home_context_empty))
            }
            Spacer(Modifier.height(6.dp))
            Button(onClick = onOpenSettings) { Text(strings.t(R.string.home_edit_context)) }
        }

        InfoCard {
            if (settings.isLinkedInConnected) {
                Text(strings.f(R.string.home_linkedin_connected, settings.linkedInName.ifBlank { settings.linkedInEmail }))
            } else {
                Text(strings.t(R.string.home_linkedin_not_connected))
            }
            Spacer(Modifier.height(6.dp))
            Button(onClick = onOpenSettings) { Text(strings.t(R.string.home_connect_linkedin)) }
        }

        if (!settings.hasLlmApiKey && !settings.llmKeyless) {
            InfoCard { Text(strings.t(R.string.home_no_llm_key)) }
        }
        if (!settings.hasVoice) {
            InfoCard { Text(strings.t(R.string.home_no_voice)) }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.t(R.string.home_workflows_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenDrafts) { Text(strings.t(R.string.home_drafts)) }
            TextButton(onClick = onOpenLog) { Text(strings.t(R.string.home_log)) }
        }

        for (workflow in WorkflowId.entries) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clickable { onOpenWorkflow(workflow) },
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = strings.t(workflow.nameRes),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (workflow.local) {
                            Text(
                                text = strings.t(R.string.home_local_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Text(strings.t(workflow.descRes), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(strings.t(R.string.common_assisted_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DraftsScreen(
    container: DesktopContainer,
    onOpen: (WorkflowId) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    var version by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<WorkflowId?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val all = remember(version) { container.drafts.list() }
    val filtered = if (query.isBlank()) {
        all
    } else {
        all.filter { saved ->
            val haystack = buildString {
                append(saved.workflow.name)
                append(' ')
                append(saved.draft.label)
                append(' ')
                for (value in saved.draft.inputs.values) append(value).append(' ')
                saved.draft.output?.blocks?.forEach { append(it.body).append(' ') }
            }
            haystack.contains(query, ignoreCase = true)
        }
    }
    PageColumn {
        TextButton(onClick = onBack) { Text(strings.t(R.string.common_back)) }
        Text(strings.t(R.string.drafts_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(strings.t(R.string.drafts_hint), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(strings.t(R.string.drafts_search)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        if (all.isEmpty()) {
            Text(strings.t(R.string.drafts_empty))
        } else if (filtered.isEmpty()) {
            Text(strings.t(R.string.drafts_no_match))
        }
        for (saved in filtered) {
            val workflow = saved.workflow
            val draft = saved.draft
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.t(workflow.nameRes),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (draft.pinned) {
                        Text(
                            text = strings.t(R.string.drafts_pinned_badge),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (draft.label.isNotBlank()) Text(draft.label)
                val updated = if (draft.updatedAt > 0) {
                    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(draft.updatedAt))
                } else {
                    ""
                }
                val preview = draft.output?.blocks?.firstOrNull()?.body?.take(120).orEmpty()
                if (preview.isNotBlank()) {
                    SelectionContainer { Text(preview, style = MaterialTheme.typography.bodySmall) }
                } else if (draft.inputs.values.all { it.isBlank() }) {
                    Text(strings.t(R.string.drafts_no_content), style = MaterialTheme.typography.bodySmall)
                }
                if (updated.isNotBlank()) Text(updated, style = MaterialTheme.typography.labelSmall)
                Row {
                    TextButton(onClick = { onOpen(workflow) }) { Text(strings.t(R.string.drafts_open)) }
                    TextButton(onClick = {
                        container.drafts.setPinned(workflow, !draft.pinned)
                        version++
                    }) { Text(strings.t(if (draft.pinned) R.string.drafts_unpin else R.string.drafts_pin)) }
                    TextButton(onClick = {
                        renameTarget = workflow
                        renameText = draft.label
                    }) { Text(strings.t(R.string.drafts_rename)) }
                    TextButton(onClick = {
                        container.drafts.clear(workflow)
                        version++
                    }) { Text(strings.t(R.string.drafts_delete)) }
                }
            }
        }
        if (all.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { confirmClear = true }) {
                Text(strings.t(R.string.drafts_clear_all), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    renameTarget?.let { workflow ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings.t(R.string.drafts_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(strings.t(R.string.drafts_label)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    container.drafts.rename(workflow, renameText)
                    renameTarget = null
                    version++
                }) { Text(strings.t(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings.t(R.string.common_cancel)) }
            },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.t(R.string.drafts_clear_confirm_title)) },
            text = { Text(strings.t(R.string.drafts_clear_confirm_body)) },
            confirmButton = {
                Button(onClick = {
                    container.drafts.clearAll()
                    confirmClear = false
                    version++
                }) { Text(strings.t(R.string.common_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(strings.t(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun LogScreen(container: DesktopContainer, onBack: () -> Unit) {
    val strings = LocalStrings.current
    val entries by container.logs.entries.collectAsState()
    var editIndex by remember { mutableStateOf<Int?>(null) }
    var editWorkflow by remember { mutableStateOf("") }
    var editHook by remember { mutableStateOf("") }
    var editFirstLine by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    PageColumn {
        TextButton(onClick = onBack) { Text(strings.t(R.string.common_back)) }
        Text(strings.t(R.string.log_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(strings.t(R.string.log_hint), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                status = runCatching { Platform.saveTextFile("log.md", container.logs.markdown()) }
                    .fold(
                        onSuccess = { file -> if (file != null) strings.t(R.string.log_export_done) else null },
                        onFailure = { error -> strings.f(R.string.log_export_failed, error.message.orEmpty()) },
                    )
            }) { Text(strings.t(R.string.log_export)) }
            if (entries.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    status = if (Platform.copyToClipboard(container.logs.markdown())) {
                        strings.t(R.string.log_export_done)
                    } else {
                        strings.f(R.string.log_export_failed, "clipboard")
                    }
                }) { Text(strings.t(R.string.common_copy)) }
            }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) {
            Text(strings.t(R.string.log_empty))
        }
        entries.forEachIndexed { index, entry ->
            InfoCard {
                Text("${entry.formattedDate()} · ${entry.workflow}", fontWeight = FontWeight.Bold)
                if (entry.hook.isNotBlank()) Text(entry.hook, style = MaterialTheme.typography.labelLarge)
                SelectionContainer { Text(entry.firstLine) }
                Row {
                    TextButton(onClick = {
                        editIndex = index
                        editWorkflow = entry.workflow
                        editHook = entry.hook
                        editFirstLine = entry.firstLine
                    }) { Text(strings.t(R.string.log_edit)) }
                    TextButton(onClick = { container.logs.deleteAt(index) }) {
                        Text(strings.t(R.string.log_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    editIndex?.let { index ->
        AlertDialog(
            onDismissRequest = { editIndex = null },
            title = { Text(strings.t(R.string.log_edit_title)) },
            text = {
                Column {
                    OutlinedTextField(editWorkflow, { editWorkflow = it }, label = { Text(strings.t(R.string.log_workflow)) }, singleLine = true)
                    OutlinedTextField(editHook, { editHook = it }, label = { Text(strings.t(R.string.log_hook)) }, singleLine = true)
                    OutlinedTextField(editFirstLine, { editFirstLine = it }, label = { Text(strings.t(R.string.log_first_line)) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    container.logs.updateAt(index, editWorkflow, editHook, editFirstLine)
                    editIndex = null
                }) { Text(strings.t(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editIndex = null }) { Text(strings.t(R.string.common_cancel)) }
            },
        )
    }
}
