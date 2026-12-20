package app.linkedinagent.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.linkedinagent.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    ui: MainViewModel.UiState,
    viewModel: MainViewModel,
    onLanguageChange: (String) -> Unit,
    onConnected: () -> Unit,
    onOpenSettings: () -> Unit,
    onDone: () -> Unit,
) {
    val settings = ui.settings
    var name by rememberSaveable { mutableStateOf(settings.name) }
    var headline by rememberSaveable { mutableStateOf(settings.headline) }
    var position by rememberSaveable { mutableStateOf(settings.position) }
    var post1 by rememberSaveable { mutableStateOf("") }
    var post2 by rememberSaveable { mutableStateOf("") }
    var post3 by rememberSaveable { mutableStateOf("") }

    // LinkedIn sign-in returns the name; fill the field if the user has not typed one.
    LaunchedEffect(settings.name) {
        if (name.isBlank() && settings.name.isNotBlank()) name = settings.name
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.onboarding_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = stringResource(R.string.onboarding_language),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onLanguageChange("en") },
                    enabled = settings.language != "en",
                ) { Text(stringResource(R.string.onboarding_language_en)) }
                OutlinedButton(
                    onClick = { onLanguageChange("fa") },
                    enabled = settings.language != "fa",
                ) { Text(stringResource(R.string.onboarding_language_fa)) }
                OutlinedButton(
                    onClick = { onLanguageChange("es") },
                    enabled = settings.language != "es",
                ) { Text(stringResource(R.string.onboarding_language_es)) }
                OutlinedButton(
                    onClick = { onLanguageChange("ar") },
                    enabled = settings.language != "ar",
                ) { Text(stringResource(R.string.onboarding_language_ar)) }
                OutlinedButton(
                    onClick = { onLanguageChange("fr") },
                    enabled = settings.language != "fr",
                ) { Text(stringResource(R.string.onboarding_language_fr)) }
            }

            ui.error?.let { Banner(it, error = true) }
            ui.message?.let { Banner(it) }

            SectionCard(title = stringResource(R.string.onboarding_profile_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledField(
                        label = stringResource(R.string.onboarding_name),
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        lines = 1,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_headline),
                        value = headline,
                        onValueChange = { headline = it },
                        hint = stringResource(R.string.onboarding_headline_hint),
                        required = true,
                        lines = 2,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_position),
                        value = position,
                        onValueChange = { position = it },
                        hint = stringResource(R.string.onboarding_position_hint),
                        required = true,
                        lines = 2,
                    )
                    if (!settings.isLinkedInConnected) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onConnected, enabled = !ui.busy) {
                                Text(stringResource(R.string.home_connect_linkedin))
                            }
                            TextButton(onClick = onOpenSettings) {
                                Text(stringResource(R.string.common_open_settings))
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.home_linkedin_connected, settings.linkedInName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionCard(title = stringResource(R.string.onboarding_voice_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_voice_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_1),
                        value = post1,
                        onValueChange = { post1 = it },
                        lines = 3,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_2),
                        value = post2,
                        onValueChange = { post2 = it },
                        lines = 3,
                    )
                    LabeledField(
                        label = stringResource(R.string.onboarding_post_3),
                        value = post3,
                        onValueChange = { post3 = it },
                        lines = 3,
                    )
                    PrimaryButton(
                        text = stringResource(
                            if (ui.busy) R.string.onboarding_generating_voice else R.string.onboarding_generate_voice,
                        ),
                        onClick = { viewModel.buildVoice(listOf(post1, post2, post3)) },
                        loading = ui.busy,
                    )
                }
            }

            PrimaryButton(
                text = stringResource(R.string.onboarding_save_continue),
                onClick = {
                    if (viewModel.finishOnboarding(name, headline, position, settings.voiceMarkdown)) {
                        onDone()
                    }
                },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
