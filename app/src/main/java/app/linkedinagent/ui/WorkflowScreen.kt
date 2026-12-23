package app.linkedinagent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.linkedinagent.R
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
@Suppress("LocalContextGetResourceValueCall")
fun WorkflowScreen(
    workflow: WorkflowId,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    sharedText: String? = null,
    onSharedTextConsumed: () -> Unit = {},
) {
    val vm: WorkflowViewModel = viewModel(key = "workflow-${workflow.name}")
    LaunchedEffect(workflow, sharedText) {
        vm.ensure(workflow)
        if (sharedText != null) {
            vm.applySharedText(sharedText)
            onSharedTextConsumed()
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfBusy by remember { mutableStateOf(false) }
    var pdfError by remember { mutableStateOf<String?>(null) }
    var calendarBusy by remember { mutableStateOf(false) }
    var calendarMessage by remember { mutableStateOf<String?>(null) }
    var calendarError by remember { mutableStateOf<String?>(null) }

    state.pendingLarge?.let { pending ->
        AlertDialog(
            onDismissRequest = vm::cancelLarge,
            title = { Text(stringResource(R.string.large_prompt_title)) },
            text = { Text(stringResource(R.string.large_prompt_body, pending.tokens)) },
            confirmButton = {
                TextButton(onClick = vm::confirmLarge) { Text(stringResource(R.string.large_prompt_send)) }
            },
            dismissButton = {
                TextButton(onClick = vm::cancelLarge) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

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
                text = stringResource(workflow.nameRes),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(workflow.descRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionCard(title = stringResource(R.string.workflow_input_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    workflow.fields.forEach { field ->
                        LabeledField(
                            label = stringResource(field.labelRes),
                            value = state.inputs[field.key].orEmpty(),
                            onValueChange = { vm.setInput(field.key, it) },
                            hint = field.hintRes?.let { stringResource(it) },
                            required = field.required,
                            lines = field.lines,
                        )
                    }
                    PrimaryButton(
                        text = stringResource(R.string.common_run),
                        onClick = vm::run,
                        loading = state.busy,
                    )
                    if (workflow.local) {
                        Text(
                            text = stringResource(R.string.home_local_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            state.error?.let { error ->
                Banner(error, error = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (error == stringResource(R.string.workflow_needs_key)) {
                        TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.common_open_settings)) }
                    }
                    TextButton(onClick = vm::dismissError) { Text(stringResource(R.string.common_clear)) }
                    if (state.canRetry) {
                        TextButton(onClick = vm::retry) { Text(stringResource(R.string.common_retry)) }
                    }
                }
            }

            if (state.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp))
                    Text(stringResource(R.string.common_running))
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = vm::cancel) { Text(stringResource(R.string.common_stop)) }
                }
                if (state.streamText.isNotBlank()) {
                    SectionCard(title = stringResource(R.string.workflow_streaming_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SelectionContainer {
                                Text(state.streamText, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = stringResource(R.string.workflow_streaming_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }

            val output = state.output
            if (output != null) {
                if (state.workflow == WorkflowId.POST && state.hooksVisible) {
                    Text(
                        text = stringResource(R.string.workflow_hooks_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    output.summary.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    output.blocks.forEach { block ->
                        HookCard(block = block, onUse = { vm.chooseHook(block) }, enabled = !state.busy)
                    }
                    if (output.footer.isNotBlank()) {
                        Text(
                            text = output.footer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.workflow_result_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (output.summary.isNotBlank()) {
                        Text(
                            text = output.summary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (state.workflow == WorkflowId.POST && state.chosenHook != null) {
                        Text(
                            text = stringResource(R.string.workflow_hook_used, state.chosenHook!!.label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.workflow == WorkflowId.POST) {
                        TextButton(onClick = vm::backToHooks) {
                            Text(stringResource(R.string.workflow_pick_other))
                        }
                    }
                    if (state.workflow == WorkflowId.HUMAN) {
                        output.blocks.firstOrNull()?.humanized?.let { humanized ->
                            ScorePanel(stringResource(R.string.human_score_before), humanized.before)
                            ScorePanel(stringResource(R.string.human_score_after), humanized.after)
                            Text(
                                text = stringResource(R.string.human_result_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    output.blocks.forEachIndexed { index, block ->
                        DraftBlockCard(
                            block = block,
                            onMarkPosted = if (workflow.canLog && block.draft) {
                                { vm.markPosted(index) }
                            } else {
                                null
                            },
                            posted = index in state.loggedIndices,
                        )
                    }
                    if (output.footer.isNotBlank()) {
                        Text(
                            text = output.footer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.loggedIndices.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.workflow_marked_posted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.workflow_log_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    if (workflow == WorkflowId.CAROUSEL) {
                        Button(
                            onClick = {
                                pdfBusy = true
                                pdfError = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            CarouselPdf.write(context, output, vm.authorName())
                                        }
                                    }
                                    pdfBusy = false
                                    result.onSuccess { file ->
                                        runCatching { CarouselPdf.share(context, file) }
                                            .onFailure { error ->
                                                pdfError = context.getString(
                                                    R.string.workflow_pdf_failed,
                                                    error.message.orEmpty(),
                                                )
                                            }
                                    }.onFailure { error ->
                                        pdfError = context.getString(
                                            R.string.workflow_pdf_failed,
                                            error.message.orEmpty(),
                                        )
                                    }
                                }
                            },
                            enabled = !pdfBusy,
                        ) {
                            Text(stringResource(if (pdfBusy) R.string.workflow_pdf_building else R.string.workflow_share_pdf))
                        }
                        pdfError?.let { Banner(it, error = true) }
                    }
                    if (workflow == WorkflowId.PLAN) {
                        Button(
                            onClick = {
                                calendarBusy = true
                                calendarError = null
                                calendarMessage = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { PlanCalendarExport.write(context, output, vm.authorName()) }
                                    }
                                    calendarBusy = false
                                    result.onSuccess { file ->
                                        if (file == null) {
                                            calendarError = context.getString(
                                                R.string.workflow_calendar_failed,
                                                "no day lines",
                                            )
                                        } else {
                                            runCatching { PlanCalendarExport.share(context, file) }
                                                .onSuccess {
                                                    calendarMessage = context.getString(R.string.workflow_calendar_done)
                                                }
                                                .onFailure { error ->
                                                    calendarError = context.getString(
                                                        R.string.workflow_calendar_failed,
                                                        error.message.orEmpty(),
                                                    )
                                                }
                                        }
                                    }.onFailure { error ->
                                        calendarError = context.getString(
                                            R.string.workflow_calendar_failed,
                                            error.message.orEmpty(),
                                        )
                                    }
                                }
                            },
                            enabled = !calendarBusy,
                        ) {
                            Text(stringResource(if (calendarBusy) R.string.workflow_pdf_building else R.string.workflow_add_calendar))
                        }
                        calendarMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        calendarError?.let { Banner(it, error = true) }
                    }
                }
                SectionCard(title = stringResource(R.string.workflow_improve_result_section)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledField(
                            label = stringResource(R.string.workflow_feedback_label),
                            value = state.feedback,
                            onValueChange = vm::setFeedback,
                            lines = 2,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = vm::regenerate, enabled = !state.busy) {
                                Text(stringResource(R.string.workflow_regenerate))
                            }
                            TextButton(onClick = vm::clearResult) { Text(stringResource(R.string.common_clear)) }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.common_assisted_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HookCard(block: ResultBlock, onUse: () -> Unit, enabled: Boolean) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (block.label.isNotBlank()) {
                AssistChip(onClick = {}, label = { Text(block.label) })
            }
            SelectionContainer {
                Text(block.body, style = MaterialTheme.typography.bodyLarge)
            }
            if (block.title.isNotBlank()) {
                Text(block.title, style = MaterialTheme.typography.bodyMedium)
            }
            PrimaryButton(
                text = stringResource(R.string.workflow_use_hook),
                onClick = onUse,
                enabled = enabled,
            )
        }
    }
}
