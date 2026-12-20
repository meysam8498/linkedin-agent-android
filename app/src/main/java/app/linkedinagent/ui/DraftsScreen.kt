package app.linkedinagent.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.workflow.WorkflowId

/** Search, pin, rename, delete and clear saved drafts. One draft exists per workflow. */
@Composable
fun DraftsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenWorkflow: (WorkflowId) -> Unit,
) {
    var revision by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<WorkflowId?>(null) }
    var renameLabel by remember { mutableStateOf("") }
    var clearConfirm by remember { mutableStateOf(false) }
    val drafts = remember(revision) { viewModel.savedDrafts() }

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
                text = stringResource(R.string.drafts_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.drafts_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LabeledField(
                label = stringResource(R.string.drafts_search),
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                lines = 1,
            )
            if (drafts.isNotEmpty()) {
                OutlinedButton(onClick = { clearConfirm = true }) {
                    Text(stringResource(R.string.drafts_clear_all))
                }
            }
            val filtered = drafts.filter { saved ->
                val label = saved.draft.label
                val workflowName = saved.workflow.name
                val content = buildString {
                    append(label)
                    append(' ')
                    append(workflowName)
                    append(' ')
                    append(saved.draft.inputs.values.joinToString(" "))
                    append(' ')
                    append(saved.draft.output?.summary.orEmpty())
                    append(' ')
                    append(saved.draft.output?.blocks?.joinToString(" ") { it.body }.orEmpty())
                }
                query.isBlank() || content.contains(query.trim(), ignoreCase = true)
            }
            if (drafts.isEmpty()) {
                Text(
                    text = stringResource(R.string.drafts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (filtered.isEmpty()) {
                Text(
                    text = stringResource(R.string.drafts_no_match),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            filtered.forEach { saved ->
                val workflow = saved.workflow
                val name = stringResource(workflow.nameRes)
                SectionCard(title = saved.draft.label.ifBlank { name }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (saved.draft.label.isNotBlank()) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val preview = buildString {
                            val input = saved.draft.inputs.values.firstOrNull { it.isNotBlank() }.orEmpty()
                            if (input.isNotBlank()) appendLine(input.take(140))
                            saved.draft.output?.summary?.takeIf { it.isNotBlank() }?.let { appendLine(it.take(140)) }
                            saved.draft.output?.blocks?.firstOrNull()?.body?.takeIf { it.isNotBlank() }?.let { append(it.take(140)) }
                        }.trim()
                        Text(
                            text = preview.ifBlank { stringResource(R.string.drafts_no_content) },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (saved.draft.pinned) {
                            Text(
                                text = stringResource(R.string.drafts_pinned_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                viewModel.setDraftPinned(workflow, !saved.draft.pinned)
                                revision++
                            }) {
                                Text(stringResource(if (saved.draft.pinned) R.string.drafts_unpin else R.string.drafts_pin))
                            }
                            TextButton(onClick = {
                                renaming = workflow
                                renameLabel = saved.draft.label
                            }) { Text(stringResource(R.string.drafts_rename)) }
                            TextButton(onClick = { onOpenWorkflow(workflow) }) {
                                Text(stringResource(R.string.drafts_open))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                viewModel.deleteDraft(workflow)
                                revision++
                            }) { Text(stringResource(R.string.drafts_delete)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    renaming?.let { workflow ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.drafts_rename_title)) },
            text = {
                LabeledField(
                    label = stringResource(R.string.drafts_label),
                    value = renameLabel,
                    onValueChange = { renameLabel = it },
                    singleLine = true,
                    lines = 1,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameDraft(workflow, renameLabel)
                    renaming = null
                    revision++
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (clearConfirm) {
        AlertDialog(
            onDismissRequest = { clearConfirm = false },
            title = { Text(stringResource(R.string.drafts_clear_confirm_title)) },
            text = { Text(stringResource(R.string.drafts_clear_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllDrafts()
                    clearConfirm = false
                    revision++
                }) { Text(stringResource(R.string.drafts_clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
