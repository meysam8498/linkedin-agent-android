package app.linkedinagent.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.core.CleanReport
import app.linkedinagent.core.HumanScore
import app.linkedinagent.core.HumanVerdict
import app.linkedinagent.workflow.HumanizedDraft
import app.linkedinagent.workflow.ResultBlock

fun copyText(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("LinkedIn Agent", text))
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    required: Boolean = false,
    lines: Int = 5,
    singleLine: Boolean = false,
    secret: Boolean = false,
) {
    val title = if (required) "$label *" else label
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(title) },
        placeholder = hint?.let { { Text(it) } },
        minLines = if (singleLine) 1 else lines.coerceAtLeast(1),
        maxLines = if (singleLine) 1 else 14,
        singleLine = singleLine,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(12.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.height(18.dp).width(18.dp),
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(text)
    }
}

@Composable
fun Banner(text: String, error: Boolean = false) {
    val container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val onContainer = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(color = container, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            color = onContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
fun CopyButton(text: String) {
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    TextButton(onClick = {
        copyText(context, text)
        copied = true
    }) {
        Text(stringResource(if (copied) R.string.common_copied else R.string.common_copy))
    }
}

@Composable
fun ScoreSummary(humanized: HumanizedDraft) {
    val after = humanized.after
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.workflow_humanize_scores, humanized.before.overall, after.overall),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VerdictChip(after.verdict)
    }
}

@Composable
fun VerdictChip(verdict: HumanVerdict) {
    val color = when (verdict) {
        HumanVerdict.PASS -> MaterialTheme.colorScheme.primary
        HumanVerdict.REVIEW -> MaterialTheme.colorScheme.secondary
        HumanVerdict.FLAGGED -> MaterialTheme.colorScheme.error
        HumanVerdict.TOO_SHORT -> MaterialTheme.colorScheme.outline
    }
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
        Text(
            text = verdictText(verdict),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun HumanizerPanel(humanized: HumanizedDraft) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.human_overall, humanized.after.overall),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            VerdictChip(humanized.after.verdict)
        }
        for ((check, score) in humanized.after.checks) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = checkLabel(check),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = score.value.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val notes = score.notes.map { noteText(it) }.filter { it.isNotBlank() }
            if (notes.isNotEmpty()) {
                Text(
                    text = notes.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val cleanNotes = cleanReportLines(humanized.report)
        if (cleanNotes.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(
                text = stringResource(R.string.workflow_clean_report),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            for (line in cleanNotes) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val flags = app.linkedinagent.core.Humanizer.flags(humanized.cleaned)
        if (flags.isNotEmpty()) {
            Text(
                text = stringResource(R.string.workflow_rewrite_notes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
            for (flag in flags) {
                val where = if (flag.line > 0) "L${flag.line}: " else ""
                Text(
                    text = where + flagText(flag),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (humanized.after.verdict == HumanVerdict.TOO_SHORT) {
            Text(
                text = stringResource(R.string.human_too_short_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.human_disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun cleanReportLines(report: CleanReport): List<String> {
    val lines = mutableListOf<String>()
    if (report.hiddenChars > 0) lines.add(stringResource(R.string.workflow_clean_hidden, report.hiddenChars))
    if (report.oddSpaces > 0) lines.add(stringResource(R.string.workflow_clean_spaces, report.oddSpaces))
    if (report.emDashes > 0) lines.add(stringResource(R.string.workflow_clean_dashes, report.emDashes))
    if (report.curlyQuotes > 0) lines.add(stringResource(R.string.workflow_clean_quotes, report.curlyQuotes))
    if (report.otherMarks > 0) lines.add(stringResource(R.string.workflow_clean_other, report.otherMarks))
    if (report.swaps.isNotEmpty()) {
        lines.add(stringResource(R.string.workflow_clean_swaps, report.swaps.size))
        report.swaps.take(8).forEach { swap -> lines.add("L${swap.line}: ${swap.from} -> ${swap.to}") }
    }
    if (report.cuts.isNotEmpty()) {
        lines.add(stringResource(R.string.workflow_clean_cuts, report.cuts.size))
        report.cuts.take(8).forEach { cut -> lines.add("L${cut.line}: ${cut.text}") }
    }
    return lines
}

@Composable
fun DraftBlockCard(
    block: ResultBlock,
    onMarkPosted: (() -> Unit)? = null,
    posted: Boolean = false,
) {
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (block.label.isNotBlank()) {
                    AssistChip(onClick = {}, label = { Text(block.label) })
                }
                if (block.draft) {
                    Text(
                        text = stringResource(R.string.workflow_chars, block.characterCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (block.title.isNotBlank()) {
                Text(block.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            SelectionContainer {
                Text(block.displayBody, style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CopyButton(block.displayBody)
                if (onMarkPosted != null) {
                    TextButton(onClick = onMarkPosted, enabled = !posted) {
                        Text(stringResource(if (posted) R.string.common_saved else R.string.workflow_mark_posted))
                    }
                }
            }
            block.humanized?.let { HumanizerPanel(it) }
        }
    }
}

@Composable
fun ScorePanel(title: String, score: HumanScore) {
    SectionCard(title = title) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.human_overall, score.overall),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                VerdictChip(score.verdict)
            }
            for ((check, value) in score.checks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = checkLabel(check),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = value.value.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val notes = value.notes.map { noteText(it) }.filter { it.isNotBlank() }
                if (notes.isNotEmpty()) {
                    Text(
                        text = notes.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(R.string.human_weakest, checkLabel(score.weakest)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
