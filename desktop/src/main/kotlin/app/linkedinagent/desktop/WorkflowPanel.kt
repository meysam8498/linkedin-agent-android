package app.linkedinagent.desktop

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.workflow.PlanCalendar
import app.linkedinagent.workflow.WorkflowId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WorkflowPanel(
    container: DesktopContainer,
    workflow: WorkflowId,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    val controller = remember(workflow) { WorkflowController(container, workflow) }
    val state by controller.state.collectAsState()
    val context = container.userContext()
    var copiedIndex by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    var fileMessage by remember { mutableStateOf<String?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }

    PageColumn {
        TextButton(onClick = onBack) { Text(strings.t(R.string.common_back)) }
        Text(
            text = strings.t(workflow.nameRes),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(strings.t(workflow.descRes), style = MaterialTheme.typography.bodyMedium)
        if (workflow.local) {
            Text(strings.t(R.string.home_local_badge), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        } else if (context.hasProfileContext) {
            Text(strings.f(R.string.workflow_context_note, context.oneLine()), style = MaterialTheme.typography.labelMedium)
        }

        SectionTitle(strings.t(R.string.workflow_input_title))
        for (field in workflow.fields) {
            OutlinedTextField(
                value = state.inputs[field.key].orEmpty(),
                onValueChange = { controller.setInput(field.key, it) },
                label = {
                    Text(strings.t(field.labelRes) + if (field.required) " *" else " (" + strings.t(R.string.common_optional) + ")")
                },
                supportingText = field.hintRes?.let { hint -> { Text(strings.t(hint)) } },
                modifier = Modifier.fillMaxWidth(),
                minLines = field.lines.coerceIn(1, 8),
                enabled = !state.busy,
            )
            Spacer(Modifier.height(4.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { controller.run(); copiedIndex = null }, enabled = !state.busy) {
                Text(strings.t(R.string.common_run))
            }
            if (state.busy) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { controller.cancel() }) { Text(strings.t(R.string.common_stop)) }
                Spacer(Modifier.width(8.dp))
                Text(strings.t(R.string.common_running))
            }
            if (state.output != null && !state.busy) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { controller.clearResult(); copiedIndex = null }) {
                    Text(strings.t(R.string.common_clear))
                }
            }
        }

        state.error?.let { error ->
            InfoCard {
                Text(error, color = MaterialTheme.colorScheme.error)
                if (state.canRetry) {
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = { controller.retry(); copiedIndex = null }) {
                        Text(strings.t(R.string.common_retry))
                    }
                }
            }
        }
        state.message?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.primary)
        }

        if (state.busy && state.streamText.isNotBlank()) {
            SectionTitle(strings.t(R.string.workflow_streaming_title))
            Text(strings.t(R.string.workflow_streaming_note), style = MaterialTheme.typography.bodySmall)
            InfoCard { SelectionContainer { Text(state.streamText) } }
        }

        val output = state.output
        if (output != null && !state.busy) {
            val showingHooks = workflow == WorkflowId.POST && state.hooksVisible
            SectionTitle(strings.t(R.string.workflow_result_title))
            if (showingHooks) {
                InfoCard { Text(strings.t(R.string.workflow_hooks_title), fontWeight = FontWeight.Bold) }
            }
            if (output.summary.isNotBlank()) {
                Text(output.summary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
            }
            output.blocks.forEachIndexed { index, block ->
                InfoCard {
                    if (block.label.isNotBlank()) Text(block.label, fontWeight = FontWeight.Bold)
                    if (block.title.isNotBlank()) Text(block.title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    SelectionContainer { Text(block.displayBody) }
                    Spacer(Modifier.height(4.dp))
                    Text(strings.f(R.string.workflow_chars, block.characterCount), style = MaterialTheme.typography.bodySmall)
                    block.humanized?.let { humanized ->
                        Text(
                            text = strings.f(R.string.workflow_humanize_scores, humanized.before.overall, humanized.after.overall),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (showingHooks) {
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = { controller.chooseHook(block); copiedIndex = null }) {
                            Text(strings.t(R.string.workflow_use_hook))
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (block.draft) {
                                Button(onClick = {
                                    if (Platform.copyToClipboard(block.displayBody)) copiedIndex = index
                                }) {
                                    Text(strings.t(if (copiedIndex == index) R.string.common_copied else R.string.common_copy))
                                }
                            }
                            if (block.draft && workflow.canLog) {
                                Spacer(Modifier.width(8.dp))
                                if (index in state.loggedIndices) {
                                    Text(strings.t(R.string.workflow_marked_posted), color = MaterialTheme.colorScheme.primary)
                                } else {
                                    TextButton(onClick = { controller.markPosted(index) }) {
                                        Text(strings.t(R.string.workflow_mark_posted))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!showingHooks && workflow == WorkflowId.POST) {
                state.chosenHook?.let { hook ->
                    Text(strings.f(R.string.workflow_hook_used, hook.label), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { controller.backToHooks() }) {
                        Text(strings.t(R.string.workflow_pick_other))
                    }
                }
            }
            if (!showingHooks && workflow == WorkflowId.CAROUSEL) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    fileMessage = null
                    fileError = null
                    scope.launch {
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                Platform.saveBytesFile("linkedin-carousel.pdf", CarouselPdf.write(output, context.name))
                            }
                        }
                        result.fold(
                            onSuccess = { file -> if (file != null) fileMessage = strings.t(R.string.workflow_pdf_saved) },
                            onFailure = { fileError = strings.f(R.string.workflow_pdf_failed, it.message.orEmpty()) },
                        )
                    }
                }) { Text(strings.t(R.string.workflow_save_pdf)) }
            }
            if (!showingHooks && workflow == WorkflowId.PLAN) {
                val ics = remember(output, context.name) { PlanCalendar.ics(output, context.name) }
                if (ics.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        fileMessage = null
                        fileError = null
                        runCatching { Platform.saveTextFile("linkedin-plan.ics", ics) }
                            .onSuccess { file -> if (file != null) fileMessage = strings.t(R.string.workflow_calendar_done) }
                            .onFailure { fileError = strings.f(R.string.workflow_calendar_failed, it.message.orEmpty()) }
                    }) { Text(strings.t(R.string.workflow_add_calendar)) }
                }
            }
            fileMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            fileError?.let { InfoCard { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (output.footer.isNotBlank()) {
                InfoCard { SelectionContainer { Text(output.footer, style = MaterialTheme.typography.bodySmall) } }
            }
            if (!showingHooks) {
                SectionTitle(strings.t(R.string.workflow_improve_result_section))
                OutlinedTextField(
                    value = state.feedback,
                    onValueChange = { controller.setFeedback(it) },
                    label = { Text(strings.t(R.string.workflow_feedback_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(4.dp))
                Button(onClick = { controller.regenerate(); copiedIndex = null }, enabled = !state.busy) {
                    Text(strings.t(R.string.workflow_regenerate))
                }
            }
            if (workflow.canLog) {
                Spacer(Modifier.height(8.dp))
                Text(strings.t(R.string.workflow_log_note), style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    state.pendingLarge?.let { pending ->
        AlertDialog(
            onDismissRequest = { controller.cancelLarge() },
            title = { Text(strings.t(R.string.large_prompt_title)) },
            text = { Text(strings.f(R.string.large_prompt_body, pending.tokens)) },
            confirmButton = {
                Button(onClick = { controller.confirmLarge() }) { Text(strings.t(R.string.large_prompt_send)) }
            },
            dismissButton = {
                TextButton(onClick = { controller.cancelLarge() }) { Text(strings.t(R.string.common_cancel)) }
            },
        )
    }
}
