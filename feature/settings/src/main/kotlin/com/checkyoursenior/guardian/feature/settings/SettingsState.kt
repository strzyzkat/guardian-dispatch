package com.checkyoursenior.guardian.feature.settings

import androidx.annotation.StringRes
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.service.AppLanguage
import com.checkyoursenior.guardian.service.WipeReport

data class SettingsState(
    val sensitivity: SensitivityProfile,
    val countdownSeconds: Int,
    val volume: VolumeStep,
    val language: AppLanguage,
    val languageChoosable: Boolean,
    val dormancyEnabled: Boolean,
    val wipe: WipeReport? = null,
    val lastWriteRefused: Boolean = false,
)

@StringRes
internal fun sentenceFor(profile: SensitivityProfile): Int = when (profile) {
    SensitivityProfile.LOW -> R.string.settings_sensitivity_low
    SensitivityProfile.BALANCED -> R.string.settings_sensitivity_balanced
    SensitivityProfile.HIGH -> R.string.settings_sensitivity_high
    SensitivityProfile.FRAIL -> R.string.settings_sensitivity_frail
}

@StringRes
internal fun sentenceFor(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.POLISH -> R.string.settings_language_polish
}

@StringRes
internal fun sentenceFor(step: VolumeStep): Int = when (step) {
    VolumeStep.QUIET -> R.string.settings_volume_quiet
    VolumeStep.MEDIUM -> R.string.settings_volume_medium
    VolumeStep.LOUD -> R.string.settings_volume_loud
}

@StringRes
internal fun sentenceFor(report: WipeReport): Int =
    if (report.complete) R.string.settings_delete_done else R.string.settings_delete_partial
