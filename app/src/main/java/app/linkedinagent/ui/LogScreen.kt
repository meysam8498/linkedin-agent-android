package app.linkedinagent.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.linkedinagent.R

/** The local post log: view, edit, delete and export entries. Nothing is sent to LinkedIn. */
@Composable
fun LogScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val entries by viewModel.logEntries.collectAsStateWithLifecycle()
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareLogTitle = stringResource(R.string.log_share_title)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) viewModel.exportLog(context.contentResolver, uri)
    }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) viewModel.exportLogCsv(context.contentResolver, uri)
    }

    var editIndex by remember { mutableStateOf<Int?>(null) }
    var editWorkflow by remember { mutableStateOf("") }
    var editHook by remember { mutableStateOf("") }
    var editFirstLine by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("← " + stringResource(R.string.common_back)) }
            }
            Text(
                text = stringResource(R.string.log_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.log_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ui.message?.let { Banner(it) }
            ui.error?.let { Banner(it, error = true) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { exportLauncher.launch("linkedin-agent-post-log.md") },
                    enabled = entries.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.log_export))
                }
                OutlinedButton(
                    onClick = { csvLauncher.launch("linkedin-agent-post-log.csv") },
                    enabled = entries.isNotEmpty(),
                ) {
                    Text("CSV")
                }
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, viewModel.logMarkdown())
                        }
                        context.startActivity(
                            android.content.Intent.createChooser(
                                intent,
                                shareLogTitle,
                            ),
                        )
                    },
                    enabled = entries.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.log_share))
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.log_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                entries.withIndex().reversed().forEach { (index, entry) ->
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${entry.formattedDate()} · ${entry.workflow}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (entry.hook.isNotBlank()) {
                                Text(
                                    text = entry.hook,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SelectionContainer {
                                Text(entry.firstLine, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        editIndex = index
                                        editWorkflow = entry.workflow
                                        editHook = entry.hook
                                        editFirstLine = entry.firstLine
                                    },
                                ) { Text(stringResource(R.string.log_edit)) }
                                TextButton(onClick = { viewModel.deleteLog(index) }) {
                                    Text(stringResource(R.string.log_delete))
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.workflow_log_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    val editing = editIndex
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { editIndex = null },
            title = { Text(stringResource(R.string.log_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledField(
                        label = stringResource(R.string.log_workflow),
                        value = editWorkflow,
                        onValueChange = { editWorkflow = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.log_hook),
                        value = editHook,
                        onValueChange = { editHook = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.log_first_line),
                        value = editFirstLine,
                        onValueChange = { editFirstLine = it },
                        lines = 2,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateLog(editing, editWorkflow, editHook, editFirstLine)
                        editIndex = null
                    },
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editIndex = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
