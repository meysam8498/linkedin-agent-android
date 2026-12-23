package app.linkedinagent.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.linkedinagent.R
import app.linkedinagent.data.BackupPreview
import app.linkedinagent.linkedin.AuthFailure
import app.linkedinagent.linkedin.AuthResult
import app.linkedinagent.net.LlmConfig
import app.linkedinagent.net.LlmPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// PasswordVisualTransformation is still the stable way to hide key fields in Material 3 here.
@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(container: DesktopContainer, onBack: () -> Unit) {
    val strings = LocalStrings.current
    val settings by container.settings.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    fun notify(text: String, error: Boolean = false) {
        status = text
        statusIsError = error
    }

    PageColumn {
        TextButton(onClick = onBack) { Text(strings.t(R.string.common_back)) }
        Text(
            text = strings.t(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        status?.let { message ->
            InfoCard {
                Text(
                    text = message,
                    color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Language
        SectionTitle(strings.t(R.string.settings_language))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val languages = listOf(
                "en" to R.string.onboarding_language_en,
                "fa" to R.string.onboarding_language_fa,
                "es" to R.string.onboarding_language_es,
                "ar" to R.string.onboarding_language_ar,
                "fr" to R.string.onboarding_language_fr,
            )
            for ((code, label) in languages) {
                val selected = settings.language == code
                if (selected) {
                    Button(onClick = { container.settings.setLanguage(code) }) { Text(strings.t(label)) }
                } else {
                    TextButton(onClick = { container.settings.setLanguage(code) }) { Text(strings.t(label)) }
                }
            }
        }

        // Theme
        SectionTitle(strings.t(R.string.settings_theme_section))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val modes = listOf(
                "system" to R.string.settings_theme_system,
                "light" to R.string.settings_theme_light,
                "dark" to R.string.settings_theme_dark,
            )
            for ((mode, label) in modes) {
                if (settings.themeMode == mode) {
                    Button(onClick = { container.settings.setThemeMode(mode) }) { Text(strings.t(label)) }
                } else {
                    TextButton(onClick = { container.settings.setThemeMode(mode) }) { Text(strings.t(label)) }
                }
            }
        }

        // Profile context
        SectionTitle(strings.t(R.string.settings_profile_section))
        var name by remember(settings.name) { mutableStateOf(settings.name) }
        var headline by remember(settings.headline) { mutableStateOf(settings.headline) }
        var position by remember(settings.position) { mutableStateOf(settings.position) }
        OutlinedTextField(name, { name = it }, label = { Text(strings.t(R.string.settings_name)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(headline, { headline = it }, label = { Text(strings.t(R.string.settings_headline)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(position, { position = it }, label = { Text(strings.t(R.string.settings_position)) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Button(onClick = {
            if (headline.isBlank() || position.isBlank()) {
                notify(strings.t(R.string.settings_profile_missing), error = true)
            } else {
                container.settings.updateProfile(name, headline, position)
                notify(strings.t(R.string.settings_profile_saved))
            }
        }) { Text(strings.t(R.string.common_save)) }

        // Voice file
        SectionTitle(strings.t(R.string.settings_voice_section))
        Text(strings.t(R.string.settings_voice_hint), style = MaterialTheme.typography.bodySmall)
        var voice by remember(settings.voiceMarkdown) { mutableStateOf(settings.voiceMarkdown) }
        OutlinedTextField(voice, { voice = it }, modifier = Modifier.fillMaxWidth(), minLines = 4)
        Spacer(Modifier.height(4.dp))
        Button(onClick = {
            container.settings.setVoice(voice)
            notify(strings.t(R.string.common_saved))
        }) { Text(strings.t(R.string.common_save)) }

        SectionTitle(strings.t(R.string.settings_voice_build_title))
        Text(strings.t(R.string.settings_voice_build_hint), style = MaterialTheme.typography.bodySmall)
        val post1 = remember { mutableStateOf("") }
        val post2 = remember { mutableStateOf("") }
        val post3 = remember { mutableStateOf("") }
        OutlinedTextField(post1.value, { post1.value = it }, label = { Text(strings.t(R.string.onboarding_post_1)) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(post2.value, { post2.value = it }, label = { Text(strings.t(R.string.onboarding_post_2)) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(post3.value, { post3.value = it }, label = { Text(strings.t(R.string.onboarding_post_3)) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        Spacer(Modifier.height(4.dp))
        var buildingVoice by remember { mutableStateOf(false) }
        Button(
            enabled = !buildingVoice,
            onClick = {
                val posts = listOf(post1.value, post2.value, post3.value).filter { it.isNotBlank() }
                if (posts.isEmpty()) {
                    notify(strings.t(R.string.onboarding_voice_need_post), error = true)
                    return@Button
                }
                val config = container.settings.llmConfig()
                if (!config.isUsable) {
                    notify(strings.t(R.string.onboarding_voice_no_key), error = true)
                    return@Button
                }
                buildingVoice = true
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            container.engine.generateVoiceFile(posts, container.userContext(), config)
                        }
                    }
                    buildingVoice = false
                    result.fold(
                        onSuccess = { generated ->
                            container.settings.setVoice(generated)
                            notify(strings.t(R.string.onboarding_voice_built))
                        },
                        onFailure = { notify(strings.f(R.string.settings_test_failed, it.message.orEmpty()), true) },
                    )
                }
            },
        ) {
            Text(strings.t(if (buildingVoice) R.string.onboarding_generating_voice else R.string.settings_voice_build_button))
        }

        // LLM API
        SectionTitle(strings.t(R.string.settings_llm_section))
        Text(strings.t(R.string.settings_llm_hint), style = MaterialTheme.typography.bodySmall)
        Text(strings.t(R.string.settings_llm_presets), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        var baseUrl by remember(settings.llmBaseUrl) { mutableStateOf(settings.llmBaseUrl) }
        var model by remember(settings.llmModel) { mutableStateOf(settings.llmModel) }
        var apiKey by remember { mutableStateOf("") }
        PresetRow(strings) { preset ->
            baseUrl = preset.baseUrl
            model = preset.model
        }
        Text(strings.t(R.string.settings_llm_presets_keyless), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        PresetRow(strings, keyless = true) { preset ->
            baseUrl = preset.baseUrl
            model = preset.model
        }
        Text(strings.t(R.string.settings_llm_presets_local), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (preset in LlmPresets.LOCAL) {
                TextButton(onClick = {
                    baseUrl = preset.baseUrl
                    model = preset.model
                }) { Text(preset.name) }
            }
        }
        Text(strings.t(R.string.settings_llm_local_hint), style = MaterialTheme.typography.bodySmall)
        Text(strings.t(R.string.settings_llm_presets_hint), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text(strings.t(R.string.settings_llm_base_url)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(model, { model = it }, label = { Text(strings.t(R.string.settings_llm_model)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text(strings.t(R.string.settings_llm_key)) },
            supportingText = {
                val hint = when {
                    settings.llmKeyless -> R.string.settings_llm_key_not_needed
                    settings.hasLlmApiKey -> R.string.settings_llm_key_kept
                    else -> R.string.settings_llm_presets_hint
                }
                Text(strings.t(hint))
            },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        var saveTokens by remember(settings.saveTokens) { mutableStateOf(settings.saveTokens) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                container.settings.setTokenSaving(!saveTokens)
                saveTokens = !saveTokens
            }) {
                Text((if (saveTokens) "✓ " else "") + strings.t(R.string.settings_token_saver))
            }
        }
        Text(strings.t(R.string.settings_token_saver_hint), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                container.settings.saveLlmConfig(baseUrl, model, apiKey.ifBlank { null })
                apiKey = ""
                notify(strings.t(if (container.settings.settings.value.hasLlmApiKey) R.string.settings_llm_key_kept else R.string.common_saved))
            }) { Text(strings.t(R.string.common_save)) }
            TextButton(onClick = {
                container.settings.clearLlmKey()
                notify(strings.t(R.string.common_saved))
            }) { Text(strings.t(R.string.settings_llm_clear_key)) }
        }
        var testing by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = !testing,
                onClick = {
                    val config = container.settings.llmConfig()
                    if (!config.isUsable) {
                        notify(strings.t(R.string.settings_key_missing), error = true)
                        return@Button
                    }
                    testing = true
                    scope.launch {
                        val result = runCatching {
                            withContext(Dispatchers.IO) { container.engine.testConnection(config) }
                        }
                        testing = false
                        result.fold(
                            onSuccess = { notify(strings.t(R.string.settings_test_ok)) },
                            onFailure = { notify(strings.f(R.string.settings_test_failed, it.message.orEmpty()), true) },
                        )
                    }
                },
            ) { Text(strings.t(if (testing) R.string.settings_testing_llm else R.string.settings_test_llm)) }
            Button(
                enabled = !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        val lines = mutableListOf<String>()
                        withContext(Dispatchers.IO) {
                            for (preset in LlmPresets.KEYLESS) {
                                val config = LlmConfig(
                                    baseUrl = preset.baseUrl,
                                    model = preset.model,
                                    apiKey = "",
                                    requiresKey = false,
                                    maxTokens = 20,
                                    temperature = 0.0,
                                )
                                val result = runCatching { container.engine.testConnection(config) }
                                lines += strings.f(
                                    R.string.settings_token_usage_line,
                                    preset.name,
                                    if (result.isSuccess) {
                                        strings.t(R.string.settings_preset_works)
                                    } else {
                                        result.exceptionOrNull()?.message.orEmpty()
                                    },
                                )
                            }
                        }
                        testing = false
                        notify(lines.joinToString("\n"))
                    }
                },
            ) { Text(strings.t(R.string.settings_presets_test_all)) }
        }

        // Token usage
        SectionTitle(strings.t(R.string.settings_token_usage_section))
        Text(strings.f(R.string.settings_token_usage_estimated, settings.totalTokensEstimated.toInt()))
        if (settings.tokensByWorkflow.isNotEmpty()) {
            Text(strings.t(R.string.settings_token_usage_by_workflow), fontWeight = FontWeight.Bold)
            for ((workflow, count) in settings.tokensByWorkflow.entries.sortedByDescending { it.value }) {
                Text(strings.f(R.string.settings_token_usage_line, workflow, count.toInt()))
            }
        }
        if (settings.tokensByProvider.isNotEmpty()) {
            Text(strings.t(R.string.settings_token_usage_by_provider), fontWeight = FontWeight.Bold)
            for ((provider, count) in settings.tokensByProvider.entries.sortedByDescending { it.value }) {
                Text(strings.f(R.string.settings_token_usage_line, provider, count.toInt()))
            }
        }
        if (settings.humanScores.isNotEmpty()) {
            val scores = settings.humanScores
            Text(
                strings.f(R.string.settings_human_history, scores.size, scores.average().toInt(), scores.max()),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(strings.t(R.string.settings_human_history_hint), style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { container.settings.resetTokens() }) { Text(strings.t(R.string.settings_token_usage_reset)) }

        // LinkedIn app
        SectionTitle(strings.t(R.string.settings_linkedin_section))
        Text(strings.t(R.string.settings_linkedin_hint), style = MaterialTheme.typography.bodySmall)
        var clientId by remember(settings.linkedInClientId) { mutableStateOf(settings.linkedInClientId) }
        var redirectUri by remember(settings.linkedInRedirectUri) { mutableStateOf(settings.linkedInRedirectUri) }
        var clientSecret by remember { mutableStateOf("") }
        OutlinedTextField(clientId, { clientId = it }, label = { Text(strings.t(R.string.settings_client_id)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(
            value = clientSecret,
            onValueChange = { clientSecret = it },
            label = { Text(strings.t(R.string.settings_client_secret)) },
            supportingText = { if (settings.hasLinkedInSecret) Text(strings.t(R.string.settings_client_secret_kept)) },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = redirectUri,
            onValueChange = { redirectUri = it },
            label = { Text(strings.t(R.string.settings_redirect_uri)) },
            supportingText = { Text(strings.t(R.string.settings_redirect_uri_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                container.settings.saveLinkedInConfig(clientId, redirectUri, clientSecret.ifBlank { null })
                clientSecret = ""
                notify(strings.t(R.string.common_saved))
            }) { Text(strings.t(R.string.common_save)) }
            Button(onClick = {
                container.settings.saveLinkedInConfig(clientId, redirectUri, clientSecret.ifBlank { null })
                clientSecret = ""
                val url = runCatching { container.auth.beginAuthorization() }.getOrNull()
                when {
                    url == null -> notify(strings.t(R.string.error_linkedin_config), error = true)
                    Platform.openInBrowser(url) -> notify(strings.t(R.string.oauth_opening))
                    else -> notify(strings.t(R.string.error_no_browser), error = true)
                }
            }) { Text(strings.t(R.string.settings_connect)) }
            if (settings.isLinkedInConnected) {
                TextButton(onClick = {
                    container.auth.disconnect()
                    notify(strings.t(R.string.home_linkedin_not_connected))
                }) { Text(strings.t(R.string.settings_disconnect)) }
            }
        }
        if (settings.isLinkedInConnected) {
            Text(strings.f(R.string.settings_connected_as, settings.linkedInName.ifBlank { settings.linkedInEmail }))
            if (settings.linkedInTokenExpiresAt > 0) {
                val expires = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.ofEpochMilli(settings.linkedInTokenExpiresAt))
                Text(strings.f(R.string.settings_token_expires, expires), style = MaterialTheme.typography.bodySmall)
            }
            Text(
                strings.t(if (settings.hasRefreshToken) R.string.settings_token_refreshable else R.string.settings_token_not_refreshable),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        var callbackUri by remember { mutableStateOf("") }
        OutlinedTextField(
            value = callbackUri,
            onValueChange = { callbackUri = it },
            label = { Text("Redirect URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(4.dp))
        Button(
            enabled = callbackUri.isNotBlank(),
            onClick = {
                scope.launch {
                    when (val result = container.auth.completeAuthorization(callbackUri.trim())) {
                        is AuthResult.Success -> {
                            callbackUri = ""
                            notify(
                                strings.f(
                                    R.string.oauth_success,
                                    result.user.name.ifBlank { result.user.email },
                                ),
                            )
                        }
                        is AuthResult.Failed -> {
                            val text = when (result.failure) {
                                AuthFailure.CANCELLED -> strings.t(R.string.oauth_cancelled)
                                AuthFailure.STATE_MISMATCH -> strings.t(R.string.oauth_state_mismatch)
                                AuthFailure.NOT_CONFIGURED -> strings.t(R.string.error_linkedin_config)
                                AuthFailure.UNAUTHORIZED -> strings.t(R.string.error_linkedin_token)
                                AuthFailure.RATE_LIMITED -> strings.t(R.string.error_linkedin_rate)
                                AuthFailure.NETWORK, AuthFailure.TIMEOUT -> strings.t(R.string.error_network)
                                AuthFailure.SERVER -> strings.f(R.string.oauth_failed, result.detail ?: "server")
                            }
                            notify(text, error = true)
                        }
                    }
                }
            },
        ) { Text(strings.t(R.string.common_ok)) }

        // Backup and restore
        SectionTitle(strings.t(R.string.settings_backup_section))
        Text(strings.t(R.string.settings_backup_hint), style = MaterialTheme.typography.bodySmall)
        var backupPassword by remember { mutableStateOf("") }
        OutlinedTextField(
            value = backupPassword,
            onValueChange = { backupPassword = it },
            label = { Text(strings.t(R.string.settings_backup_password)) },
            supportingText = { Text(strings.t(R.string.settings_backup_password_hint)) },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        var pendingImport by remember { mutableStateOf<String?>(null) }
        var pendingPreview by remember { mutableStateOf<BackupPreview?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                runCatching { container.backup.exportJson(password = backupPassword.ifBlank { null }) }
                    .onSuccess { json ->
                        runCatching { Platform.saveTextFile("linkedin-agent-backup.json", json) }
                            .onSuccess { file -> if (file != null) notify(strings.t(R.string.backup_export_done)) }
                            .onFailure { notify(strings.f(R.string.backup_failed, it.message.orEmpty()), true) }
                    }
                    .onFailure { notify(strings.f(R.string.backup_failed, it.message.orEmpty()), true) }
            }) { Text(strings.t(R.string.settings_backup_export)) }
            Button(onClick = {
                runCatching { Platform.openTextFile() }
                    .onSuccess { file ->
                        if (file != null) {
                            val raw = file.second
                            runCatching { container.backup.previewJson(raw, backupPassword.ifBlank { null }) }
                                .onSuccess { preview ->
                                    pendingImport = raw
                                    pendingPreview = preview
                                }
                                .onFailure { notify(strings.f(R.string.backup_failed, it.message.orEmpty()), true) }
                        }
                    }
                    .onFailure { notify(strings.f(R.string.backup_failed, it.message.orEmpty()), true) }
            }) { Text(strings.t(R.string.settings_backup_import)) }
        }

        pendingImport?.let { raw ->
            pendingPreview?.let { preview ->
                AlertDialog(
                    onDismissRequest = { pendingImport = null; pendingPreview = null },
                    title = { Text(strings.t(R.string.backup_confirm_title)) },
                    text = {
                        Text(
                            strings.f(
                                R.string.backup_confirm_body,
                                preview.name,
                                preview.headline,
                                preview.logCount,
                                preview.draftCount,
                            ),
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            runCatching { container.backup.importJson(raw, backupPassword.ifBlank { null }) }
                                .onSuccess {
                                    pendingImport = null
                                    pendingPreview = null
                                    notify(strings.t(R.string.backup_import_done))
                                }
                                .onFailure {
                                    pendingImport = null
                                    pendingPreview = null
                                    notify(strings.f(R.string.backup_failed, it.message.orEmpty()), true)
                                }
                        }) { Text(strings.t(R.string.backup_confirm_restore)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingImport = null; pendingPreview = null }) {
                            Text(strings.t(R.string.common_cancel))
                        }
                    },
                )
            }
        }

        SectionTitle(strings.t(R.string.settings_about_title))
        Text(strings.t(R.string.settings_about_body), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PresetRow(strings: Strings, keyless: Boolean = false, onPick: (app.linkedinagent.net.LlmPreset) -> Unit) {
    val presets = if (keyless) LlmPresets.KEYLESS else LlmPresets.KEYED
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (preset in presets) {
                TextButton(onClick = { onPick(preset) }) { Text(preset.name) }
            }
        }
        Text(
            text = presets.joinToString(" · ") { it.keyPage },
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
