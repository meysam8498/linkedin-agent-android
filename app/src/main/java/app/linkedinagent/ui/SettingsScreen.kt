package app.linkedinagent.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.linkedinagent.R
import app.linkedinagent.net.LlmPresets
import app.linkedinagent.workflow.WorkflowId
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    ui: MainViewModel.UiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onConnectLinkedIn: () -> Unit,
) {
    val settings = ui.settings
    val context = LocalContext.current

    var language by rememberSaveable { mutableStateOf(settings.language) }
    var clientId by rememberSaveable { mutableStateOf(settings.linkedInClientId) }
    var redirectUri by rememberSaveable { mutableStateOf(settings.linkedInRedirectUri) }
    // Secrets stay in memory only, never in the saved instance state.
    var clientSecret by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(settings.name) }
    var headline by rememberSaveable { mutableStateOf(settings.headline) }
    var position by rememberSaveable { mutableStateOf(settings.position) }
    var voice by rememberSaveable { mutableStateOf(settings.voiceMarkdown) }
    var baseUrl by rememberSaveable { mutableStateOf(settings.llmBaseUrl) }
    var model by rememberSaveable { mutableStateOf(settings.llmModel) }
    var apiKey by remember { mutableStateOf("") }
    var voicePost1 by rememberSaveable { mutableStateOf("") }
    var voicePost2 by rememberSaveable { mutableStateOf("") }
    var voicePost3 by rememberSaveable { mutableStateOf("") }
    var backupPassword by remember { mutableStateOf("") }
    var crashDsn by rememberSaveable { mutableStateOf(settings.crashDsn) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(context.contentResolver, uri, backupPassword)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importBackup(context.contentResolver, uri, backupPassword)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.setWeeklyReminder(true)
    }
    val toggleReminder: (Boolean) -> Unit = { enabled ->
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setWeeklyReminder(enabled)
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshLinkedInStatus() }
    LaunchedEffect(settings.voiceMarkdown) { voice = settings.voiceMarkdown }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("← " + stringResource(R.string.common_back)) }
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )

            ui.message?.let { Banner(it) }
            ui.error?.let { Banner(it, error = true) }

            SectionCard(title = stringResource(R.string.settings_language)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            language = "en"
                            onLanguageChange("en")
                        },
                        enabled = language != "en",
                    ) { Text(stringResource(R.string.onboarding_language_en)) }
                    OutlinedButton(
                        onClick = {
                            language = "fa"
                            onLanguageChange("fa")
                        },
                        enabled = language != "fa",
                    ) { Text(stringResource(R.string.onboarding_language_fa)) }
                    OutlinedButton(
                        onClick = {
                            language = "es"
                            onLanguageChange("es")
                        },
                        enabled = language != "es",
                    ) { Text(stringResource(R.string.onboarding_language_es)) }
                    OutlinedButton(
                        onClick = {
                            language = "ar"
                            onLanguageChange("ar")
                        },
                        enabled = language != "ar",
                    ) { Text(stringResource(R.string.onboarding_language_ar)) }
                    OutlinedButton(
                        onClick = {
                            language = "fr"
                            onLanguageChange("fr")
                        },
                        enabled = language != "fr",
                    ) { Text(stringResource(R.string.onboarding_language_fr)) }
                }
            }

            SectionCard(title = stringResource(R.string.settings_theme_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.setThemeMode("system") },
                            enabled = settings.themeMode != "system",
                        ) { Text(stringResource(R.string.settings_theme_system)) }
                        OutlinedButton(
                            onClick = { viewModel.setThemeMode("light") },
                            enabled = settings.themeMode != "light",
                        ) { Text(stringResource(R.string.settings_theme_light)) }
                        OutlinedButton(
                            onClick = { viewModel.setThemeMode("dark") },
                            enabled = settings.themeMode != "dark",
                        ) { Text(stringResource(R.string.settings_theme_dark)) }
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_reminder_title)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_reminder_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.weeklyReminder,
                        onCheckedChange = toggleReminder,
                    )
                }
            }

            SectionCard(title = stringResource(R.string.settings_linkedin_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_linkedin_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_client_id),
                        value = clientId,
                        onValueChange = { clientId = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_client_secret),
                        value = clientSecret,
                        onValueChange = { clientSecret = it },
                        hint = if (settings.hasLinkedInSecret) {
                            stringResource(R.string.settings_client_secret_kept)
                        } else {
                            null
                        },
                        singleLine = true,
                        lines = 1,
                        secret = true,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_redirect_uri),
                        value = redirectUri,
                        onValueChange = { redirectUri = it },
                        hint = stringResource(R.string.settings_redirect_uri_hint),
                        singleLine = true,
                        lines = 1,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                viewModel.saveLinkedIn(clientId, redirectUri, clientSecret)
                                clientSecret = ""
                            },
                        ) { Text(stringResource(R.string.common_save)) }
                        TextButton(
                            onClick = {
                                viewModel.saveLinkedIn(clientId, redirectUri, clientSecret)
                                clientSecret = ""
                                onConnectLinkedIn()
                            },
                        ) { Text(stringResource(R.string.settings_connect)) }
                        if (settings.isLinkedInConnected) {
                            TextButton(onClick = viewModel::disconnectLinkedIn) {
                                Text(stringResource(R.string.settings_disconnect))
                            }
                        }
                    }
                    if (settings.isLinkedInConnected) {
                        Text(
                            text = stringResource(R.string.settings_connected_as, settings.linkedInName),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (settings.linkedInTokenExpiresAt > 0) {
                            Text(
                                text = stringResource(
                                    R.string.settings_token_expires,
                                    formatDate(settings.linkedInTokenExpiresAt),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = stringResource(
                                if (settings.hasRefreshToken) {
                                    R.string.settings_token_refreshable
                                } else {
                                    R.string.settings_token_not_refreshable
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ui.linkedInNotice?.let { Banner(it) }
                }
            }

            SectionCard(title = stringResource(R.string.settings_profile_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledField(
                        label = stringResource(R.string.settings_name),
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_headline),
                        value = headline,
                        onValueChange = { headline = it },
                        required = true,
                        lines = 2,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_position),
                        value = position,
                        onValueChange = { position = it },
                        required = true,
                        lines = 2,
                    )
                    TextButton(onClick = { viewModel.saveProfile(name, headline, position) }) {
                        Text(stringResource(R.string.common_save))
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_voice_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_voice_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_voice_section),
                        value = voice,
                        onValueChange = { voice = it },
                        lines = 10,
                    )
                    TextButton(onClick = { viewModel.saveVoice(voice) }) {
                        Text(stringResource(R.string.common_save))
                    }
                    Text(
                        text = stringResource(R.string.settings_voice_build_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_voice_build_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_1),
                        value = voicePost1,
                        onValueChange = { voicePost1 = it },
                        lines = 3,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_2),
                        value = voicePost2,
                        onValueChange = { voicePost2 = it },
                        lines = 3,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_3),
                        value = voicePost3,
                        onValueChange = { voicePost3 = it },
                        lines = 3,
                    )
                    PrimaryButton(
                        text = stringResource(
                            if (ui.busy) R.string.onboarding_generating_voice else R.string.settings_voice_build_button,
                        ),
                        onClick = {
                            viewModel.buildVoice(listOf(voicePost1, voicePost2, voicePost3))
                        },
                        loading = ui.busy,
                    )
                }
            }

            SectionCard(title = stringResource(R.string.settings_llm_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_llm_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.settings_llm_presets),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (preset in LlmPresets.KEYED) {
                            PresetButton(preset, baseUrl, onPick = { baseUrl = preset.baseUrl; model = preset.model })
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_llm_presets_keyless),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (preset in LlmPresets.KEYLESS) {
                            PresetButton(preset, baseUrl, onPick = { baseUrl = preset.baseUrl; model = preset.model })
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_llm_presets_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_llm_base_url),
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_llm_model),
                        value = model,
                        onValueChange = { model = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_llm_key),
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        hint = when {
                            LlmPresets.needsNoKey(baseUrl) -> stringResource(R.string.settings_llm_key_not_needed)
                            settings.hasLlmApiKey -> stringResource(R.string.settings_llm_key_kept)
                            else -> null
                        },
                        singleLine = true,
                        lines = 1,
                        secret = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                viewModel.saveLlm(baseUrl, model, apiKey)
                                apiKey = ""
                            },
                        ) { Text(stringResource(R.string.common_save)) }
                        TextButton(
                            onClick = {
                                // Test the values on screen, not an older saved key or URL.
                                viewModel.saveLlm(baseUrl, model, apiKey)
                                apiKey = ""
                                viewModel.testLlm()
                            },
                            enabled = !ui.testing,
                        ) {
                            Text(
                                stringResource(
                                    if (ui.testing) R.string.settings_testing_llm else R.string.settings_test_llm,
                                ),
                            )
                        }
                        if (settings.hasLlmApiKey) {
                            TextButton(
                                onClick = {
                                    apiKey = ""
                                    viewModel.clearLlmKey()
                                },
                            ) { Text(stringResource(R.string.settings_llm_clear_key)) }
                        }
                    }
                    OutlinedButton(onClick = viewModel::testAllPresets, enabled = !ui.testing) {
                        Text(stringResource(if (ui.testing) R.string.settings_testing_llm else R.string.settings_presets_test_all))
                    }
                    ui.testResult?.let { Banner(it) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_token_saver),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_token_saver_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.saveTokens,
                            onCheckedChange = viewModel::setTokenSaving,
                        )
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_backup_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_backup_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.settings_backup_password),
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        hint = stringResource(R.string.settings_backup_password_hint),
                        singleLine = true,
                        lines = 1,
                        secret = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { backupExportLauncher.launch("linkedin-agent-backup.json") }) {
                            Text(stringResource(R.string.settings_backup_export))
                        }
                        OutlinedButton(onClick = { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                            Text(stringResource(R.string.settings_backup_import))
                        }
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_crash_log_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_crash_reporting_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_crash_reporting_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.crashOptIn,
                            onCheckedChange = { viewModel.saveCrashReporting(it, crashDsn) },
                        )
                    }
                    LabeledField(
                        label = stringResource(R.string.settings_crash_dsn),
                        value = crashDsn,
                        onValueChange = { crashDsn = it },
                        hint = stringResource(R.string.settings_crash_dsn_hint),
                        singleLine = true,
                        lines = 1,
                    )
                    OutlinedButton(onClick = { viewModel.saveCrashReporting(settings.crashOptIn, crashDsn) }) {
                        Text(stringResource(R.string.common_save))
                    }
                    val crashText = app.linkedinagent.core.CrashReporter.read(context)
                    Text(
                        text = if (crashText.isBlank()) stringResource(R.string.settings_crash_log_empty) else crashText.take(500),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val shareCrashLabel = stringResource(R.string.settings_crash_log_share)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { app.linkedinagent.core.CrashReporter.clear(context) },
                            enabled = crashText.isNotBlank(),
                        ) { Text(stringResource(R.string.common_clear)) }
                        OutlinedButton(
                            onClick = {
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, crashText)
                                }
                                context.startActivity(android.content.Intent.createChooser(intent, shareCrashLabel))
                            },
                            enabled = crashText.isNotBlank(),
                        ) { Text(shareCrashLabel) }
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_token_usage_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_token_usage_estimated, ui.settings.totalTokensEstimated),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.tokensByWorkflow.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_token_usage_by_workflow),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        settings.tokensByWorkflow.entries.sortedByDescending { it.value }.forEach { (key, count) ->
                            val name = WorkflowId.entries.firstOrNull { it.name == key }?.let { stringResource(it.nameRes) } ?: key
                            Text(
                                text = stringResource(R.string.settings_token_usage_line, name, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (settings.tokensByProvider.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_token_usage_by_provider),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        settings.tokensByProvider.entries.sortedByDescending { it.value }.forEach { (key, count) ->
                            Text(
                                text = stringResource(R.string.settings_token_usage_line, key, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (ui.settings.humanScores.isNotEmpty()) {
                        val scores = ui.settings.humanScores
                        Text(
                            text = stringResource(
                                R.string.settings_human_history,
                                scores.size,
                                scores.average().toInt(),
                                scores.max(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = { viewModel.resetTokens() }) { Text(stringResource(R.string.settings_token_usage_reset)) }
                }
            }

            SectionCard(title = stringResource(R.string.settings_about_title)) {
                Text(
                    text = stringResource(R.string.settings_about_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    ui.pendingBackup?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::cancelImportBackup,
            title = { Text(stringResource(R.string.backup_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_confirm_body,
                        preview.name.ifBlank { "-" },
                        preview.headline.ifBlank { "-" },
                        preview.logCount,
                        preview.draftCount,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmImportBackup) {
                    Text(stringResource(R.string.backup_confirm_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelImportBackup) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun PresetButton(preset: app.linkedinagent.net.LlmPreset, baseUrl: String, onPick: () -> Unit) {
    val selected = baseUrl.trim().trimEnd('/') == preset.baseUrl
    OutlinedButton(onClick = onPick, enabled = !selected) {
        Text(if (selected) "✓ " + preset.name else preset.name)
    }
}

private fun formatDate(epochMillis: Long): String = DateTimeFormatter
    .ofPattern("yyyy-MM-dd HH:mm")
    .withZone(ZoneId.systemDefault())
    .format(Instant.ofEpochMilli(epochMillis))
