package com.checkyoursenior.guardian

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.checkyoursenior.guardian.feature.settings.SettingsScreen
import com.checkyoursenior.guardian.feature.settings.SettingsState
import com.checkyoursenior.guardian.feature.settings.VolumeStep
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.DormancySettings
import com.checkyoursenior.guardian.service.LanguageSettings
import com.checkyoursenior.guardian.service.SensitivitySettings
import com.checkyoursenior.guardian.service.WipeReport
import kotlinx.coroutines.launch

@Composable
@Suppress("LongParameterList")
fun SettingsHost(
    sensitivity: SensitivitySettings,
    alarm: AlarmSettings,
    language: LanguageSettings,
    dormancy: DormancySettings,
    wipe: suspend () -> WipeReport,
    onDiagnostics: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var revision by remember { mutableStateOf(0) }
    var report by remember { mutableStateOf<WipeReport?>(null) }

    var refused by remember { mutableStateOf(false) }

    val state = remember(revision, report) {
        SettingsState(
            sensitivity = sensitivity.profile,
            countdownSeconds = alarm.countdownSeconds,
            volume = VolumeStep.nearest(alarm.sirenVolumePercent),
            language = language.language,
            languageChoosable = language.canChoose,
            dormancyEnabled = dormancy.dormantTierEnabled,
            wipe = report,
            lastWriteRefused = refused,
        )
    }

    SettingsScreen(
        state = state,
        onSensitivity = {
            refused = !sensitivity.setProfile(it)
            revision++
        },
        onCountdownSeconds = {
            refused = !alarm.setCountdownSeconds(it)
            revision++
        },
        onVolume = {
            refused = !alarm.setSirenVolumePercent(it.percent)
            revision++
        },
        onLanguage = {
            language.language = it
            revision++
        },
        onDormancy = {
            refused = !dormancy.setDormantTierEnabled(it)
            revision++
        },
        onDeleteEverything = {
            scope.launch {
                report = wipe()
                revision++
            }
        },
        onDiagnostics = onDiagnostics,
        onDone = onDone,
        modifier = modifier,
    )
}
