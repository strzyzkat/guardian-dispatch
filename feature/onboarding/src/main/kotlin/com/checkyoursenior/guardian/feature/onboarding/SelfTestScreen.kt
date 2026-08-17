package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import kotlinx.coroutines.launch

@Composable
fun SelfTestScreen(
    selfTest: SelfTest,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<SelfTestOutcome?>(null) }

    OnboardingScaffold(
        headline = R.string.onboarding_selftest_headline,
        nextLabel = if (outcome is SelfTestOutcome.Completed) {
            R.string.onboarding_selftest_finish
        } else {
            R.string.onboarding_next
        },
        onNext = onNext,
        onBack = onBack,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.onboarding_selftest_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().testTag(TAG_SELFTEST_BODY),
        )

        if (running) {
            Running()
        } else {
            RunButton(
                hasRun = outcome != null,
                onRun = {
                    running = true
                    scope.launch {
                        outcome = selfTest.run()
                        running = false
                    }
                },
            )
        }

        when (val settled = outcome) {
            is SelfTestOutcome.Completed -> {
                MessagePreview(settled.messagePreview)
                if (!settled.checkTimeSaved) {
                    CheckTimeNotSaved()
                }
            }

            is SelfTestOutcome.Unavailable -> Blocked(settled.reason)
            null -> Unit
        }
    }
}

@Composable
private fun Running() {
    Column(modifier = Modifier.fillMaxWidth().testTag(TAG_SELFTEST_RUNNING)) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.onboarding_selftest_running),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

@Composable
private fun RunButton(hasRun: Boolean, onRun: () -> Unit) {
    OutlinedButton(
        onClick = onRun,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .testTag(TAG_SELFTEST_RUN),
    ) {
        Text(
            text = stringResource(
                if (hasRun) R.string.onboarding_selftest_run_again else R.string.onboarding_selftest_run,
            ),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun MessagePreview(message: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.onboarding_selftest_preview_lead),
            style = MaterialTheme.typography.titleMedium,
        )
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth().testTag(TAG_SELFTEST_PREVIEW),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(GuardianDimens.EdgePadding),
            )
        }
    }
}

@Composable
private fun CheckTimeNotSaved() {
    Text(
        text = stringResource(R.string.onboarding_selftest_time_not_saved),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().testTag(TAG_SELFTEST_TIME_NOT_SAVED),
    )
}

@Composable
private fun Blocked(reason: SelfTestBlocker) {
    Text(
        text = stringResource(
            when (reason) {
                SelfTestBlocker.NO_SENSORS -> R.string.onboarding_selftest_no_sensors
                SelfTestBlocker.NOT_MONITORING -> R.string.onboarding_selftest_not_monitoring
                SelfTestBlocker.NO_CONTACTS -> R.string.onboarding_selftest_no_contacts
                SelfTestBlocker.CONTACTS_UNREADABLE -> R.string.onboarding_selftest_contacts_unreadable
                SelfTestBlocker.INCIDENT_IN_PROGRESS -> R.string.onboarding_selftest_busy
            },
        ),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth().testTag(TAG_SELFTEST_BLOCKED),
    )
}

internal const val TAG_SELFTEST_BODY = "onboarding-selftest-body"
internal const val TAG_SELFTEST_RUN = "onboarding-selftest-run"
internal const val TAG_SELFTEST_RUNNING = "onboarding-selftest-running"
internal const val TAG_SELFTEST_PREVIEW = "onboarding-selftest-preview"
internal const val TAG_SELFTEST_BLOCKED = "onboarding-selftest-blocked"
internal const val TAG_SELFTEST_TIME_NOT_SAVED = "onboarding-selftest-time-not-saved"
