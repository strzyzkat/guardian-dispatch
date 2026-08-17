package com.checkyoursenior.guardian.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianSelectionMark
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.AppLanguage

@Composable
@Suppress("LongParameterList", "LongMethod")
fun SettingsScreen(
    state: SettingsState,
    onSensitivity: (SensitivityProfile) -> Unit,
    onCountdownSeconds: (Int) -> Unit,
    onVolume: (VolumeStep) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onDormancy: (Boolean) -> Unit,
    onDeleteEverything: () -> Unit,
    onDiagnostics: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_SETTINGS),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(stringResource(R.string.settings_headline), style = MaterialTheme.typography.headlineMedium)

        if (state.lastWriteRefused) {
            WriteRefused()
        }

        Section(stringResource(R.string.settings_sensitivity_title)) {
            ChoiceGroup(
                options = SensitivityProfile.entries,
                selected = state.sensitivity,
                label = { stringResource(sentenceFor(it)) },
                tag = { sensitivityTag(it) },
                onSelect = onSensitivity,
            )
            Note(stringResource(R.string.settings_sensitivity_effect), TAG_SENSITIVITY_EFFECT)
        }

        Section(stringResource(R.string.settings_countdown_title)) {
            Note(stringResource(R.string.settings_countdown_body), TAG_COUNTDOWN_BODY)
            ChoiceGroup(
                options = AlarmSettings.COUNTDOWN_SECONDS,
                selected = state.countdownSeconds,
                label = { pluralStringResource(R.plurals.settings_countdown_option, it, it) },
                tag = { countdownTag(it) },
                onSelect = onCountdownSeconds,
            )
        }

        Section(stringResource(R.string.settings_volume_title)) {
            ChoiceGroup(
                options = VolumeStep.entries,
                selected = state.volume,
                label = { stringResource(sentenceFor(it)) },
                tag = { volumeTag(it) },
                onSelect = onVolume,
            )
            Note(stringResource(R.string.settings_volume_body), TAG_VOLUME_BODY)
        }

        Section(stringResource(R.string.settings_language_title)) {
            if (state.languageChoosable) {
                ChoiceGroup(
                    options = AppLanguage.entries,
                    selected = state.language,
                    label = { stringResource(sentenceFor(it)) },
                    tag = { languageTag(it) },
                    onSelect = onLanguage,
                )
                Note(stringResource(R.string.settings_language_body), TAG_LANGUAGE_BODY)
            } else {
                Note(stringResource(R.string.settings_language_follows_phone), TAG_LANGUAGE_FOLLOWS_PHONE)
            }
        }

        Section(stringResource(R.string.settings_dormancy_title)) {
            Note(stringResource(R.string.settings_dormancy_body), TAG_DORMANCY_BODY)
            ToggleRow(
                label = stringResource(
                    if (state.dormancyEnabled) R.string.settings_dormancy_on else R.string.settings_dormancy_off,
                ),
                checked = state.dormancyEnabled,
                onCheckedChange = onDormancy,
            )
        }

        Section(stringResource(R.string.settings_privacy_title)) {
            Note(stringResource(R.string.settings_privacy_body), TAG_PRIVACY_BODY)
            DeleteEverything(onDeleteEverything)
            state.wipe?.let { Note(stringResource(sentenceFor(it)), TAG_WIPE_RESULT) }
        }

        Section(stringResource(R.string.settings_diagnostics_title)) {
            Note(stringResource(R.string.settings_diagnostics_body), TAG_DIAGNOSTICS_BODY)
            OutlinedButton(
                onClick = onDiagnostics,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_DIAGNOSTICS),
            ) {
                Text(stringResource(R.string.settings_diagnostics_open))
            }
        }

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DONE),
        ) {
            Text(stringResource(R.string.settings_done))
        }
    }
}

@Composable
private fun WriteRefused() {
    Text(
        text = stringResource(R.string.settings_not_saved),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(TAG_NOT_SAVED),
    )
}

@Composable
private fun DeleteEverything(onDeleteEverything: () -> Unit) {
    var asking by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { asking = true },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .testTag(TAG_DELETE),
    ) {
        Text(stringResource(R.string.settings_delete))
    }

    if (asking) {
        Note(stringResource(R.string.settings_delete_explain), TAG_DELETE_EXPLAIN)
        Button(
            onClick = {
                onDeleteEverything()
                asking = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DELETE_CONFIRM),
        ) {
            Text(stringResource(R.string.settings_delete_confirm))
        }
        OutlinedButton(
            onClick = { asking = false },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DELETE_CANCEL),
        ) {
            Text(stringResource(R.string.settings_delete_cancel))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(GuardianDimens.EdgePadding),
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun <T> ChoiceGroup(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    tag: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) },
                    )
                    .testTag(tag(option)),
            ) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
                    horizontalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GuardianSelectionMark(isSelected)
                    Text(text = label(option), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .testTag(TAG_DORMANCY),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Row(label: String, control: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        control()
    }
}

@Composable
private fun Note(text: String, tag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag(tag),
    )
}

internal const val TAG_SETTINGS = "settings"
internal const val TAG_DONE = "settings-done"
internal const val TAG_SENSITIVITY_EFFECT = "settings-sensitivity-effect"
internal const val TAG_COUNTDOWN_BODY = "settings-countdown-body"
internal const val TAG_VOLUME_BODY = "settings-volume-body"
internal const val TAG_LANGUAGE_BODY = "settings-language-body"
internal const val TAG_LANGUAGE_FOLLOWS_PHONE = "settings-language-follows-phone"
internal const val TAG_DORMANCY_BODY = "settings-dormancy-body"
internal const val TAG_DORMANCY = "settings-dormancy"
internal const val TAG_PRIVACY_BODY = "settings-privacy-body"
internal const val TAG_DIAGNOSTICS_BODY = "settings-diagnostics-body"
internal const val TAG_DIAGNOSTICS = "settings-diagnostics"
internal const val TAG_DELETE = "settings-delete"
internal const val TAG_DELETE_EXPLAIN = "settings-delete-explain"
internal const val TAG_DELETE_CONFIRM = "settings-delete-confirm"
internal const val TAG_DELETE_CANCEL = "settings-delete-cancel"
internal const val TAG_WIPE_RESULT = "settings-wipe-result"
internal const val TAG_NOT_SAVED = "settings-not-saved"

internal fun sensitivityTag(profile: SensitivityProfile) = "settings-sensitivity-${profile.name}"
internal fun countdownTag(seconds: Int) = "settings-countdown-$seconds"
internal fun volumeTag(step: VolumeStep) = "settings-volume-${step.name}"
internal fun languageTag(language: AppLanguage) = "settings-language-${language.name}"
