package app.linkedinagent.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.net.LlmPresets
import app.linkedinagent.workflow.WorkflowId
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    ui: MainViewModel.UiState,
    onOpenSettings: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenDrafts: () -> Unit,
    onOpenWorkflow: (WorkflowId) -> Unit,
    onConnectLinkedIn: () -> Unit,
    onCheckLinkedIn: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissError: () -> Unit,
) {
    val settings = ui.settings
    val context = LocalContext.current
    LaunchedEffect(Unit) { onCheckLinkedIn() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenDrafts) {
                    Text(stringResource(R.string.home_drafts))
                }
                TextButton(onClick = onOpenLog) {
                    Text(stringResource(R.string.home_log))
                }
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.home_settings))
                }
            }
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ui.message?.let { Banner(it) }
            ui.error?.let { Banner(it, error = true) }
            ui.updateAvailable?.let { tag ->
                Banner(stringResource(R.string.home_update_available, tag))
                TextButton(onClick = {
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://github.com/meysam8498/linkedin-agent-android/releases/latest"),
                    )
                    context.startActivity(intent)
                }) { Text(stringResource(R.string.home_download)) }
            }
            if (ui.message != null || ui.error != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ui.message != null) TextButton(onClick = onDismissMessage) { Text(stringResource(R.string.common_ok)) }
                    if (ui.error != null) TextButton(onClick = onDismissError) { Text(stringResource(R.string.common_ok)) }
                }
            }

            SectionCard(title = stringResource(R.string.home_context_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (settings.hasProfileContext) {
                        Text(
                            text = settings.headline,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = settings.position,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.home_context_empty),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.home_edit_context))
                    }
                }
            }

            SectionCard(title = "LinkedIn") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (settings.isLinkedInConnected) {
                            stringResource(R.string.home_linkedin_connected, settings.linkedInName)
                        } else {
                            stringResource(R.string.home_linkedin_not_connected)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.isLinkedInConnected && settings.linkedInTokenExpiresAt > 0) {
                        Text(
                            text = stringResource(
                                R.string.home_linkedin_expires,
                                formatHomeDate(settings.linkedInTokenExpiresAt),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ui.linkedInNotice?.let { Banner(it) }
                    if (!settings.isLinkedInConnected) {
                        TextButton(onClick = onConnectLinkedIn, enabled = !ui.busy) {
                            Text(stringResource(R.string.home_connect_linkedin))
                        }
                    }
                }
            }

            if (!settings.hasLlmApiKey && !LlmPresets.isKeyless(settings.llmBaseUrl)) {
                Banner(stringResource(R.string.home_no_llm_key))
            }
            if (!settings.hasVoice) {
                Banner(stringResource(R.string.home_no_voice))
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.home_workflows_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            WorkflowId.entries.forEach { workflow ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClickLabel = stringResource(workflow.nameRes),
                        ) { onOpenWorkflow(workflow) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(workflow.nameRes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (workflow.local) {
                                AssistChip(
                                    onClick = {},
                                    label = { Text(stringResource(R.string.home_local_badge)) },
                                )
                            }
                        }
                        Text(
                            text = stringResource(workflow.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.width(1.dp))
            Text(
                text = stringResource(R.string.common_assisted_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }
}

private fun formatHomeDate(epochMillis: Long): String = DateTimeFormatter
    .ofPattern("yyyy-MM-dd HH:mm")
    .withZone(ZoneId.systemDefault())
    .format(Instant.ofEpochMilli(epochMillis))
