package com.checkyoursenior.guardian.feature.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.power.OemBatteryKiller

@Composable
fun PermissionScreen(
    step: PermissionStep,
    stepNumber: Int,
    stepCount: Int,
    onAllow: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    oemGuidance: OemBatteryKiller = thisPhonesKiller(),
) {
    val copy = copyFor(step)
    var whyOpen by remember(step) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_PERMISSION_SCREEN),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(
            text = stringResource(R.string.onboarding_step_progress, stepNumber, stepCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(TAG_PROGRESS),
        )

        Text(
            text = stringResource(copy.headline),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_HEADLINE),
        )

        Text(
            text = stringResource(copy.rationale),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_RATIONALE),
        )

        Why(open = whyOpen, body = copy.why, onToggle = { whyOpen = !whyOpen })

        if (step == PermissionStep.BATTERY_OPTIMISATION) OemGuidance(oemGuidance)

        Button(
            onClick = onAllow,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_ALLOW),
        ) {
            Text(
                text = stringResource(R.string.onboarding_allow),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        if (step.skippable) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_SKIP),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_skip),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun Why(open: Boolean, @StringRes body: Int, onToggle: () -> Unit) {
    TextButton(
        onClick = onToggle,
        modifier = Modifier
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .testTag(TAG_WHY_TOGGLE),
    ) {
        Text(
            text = stringResource(if (open) R.string.onboarding_why_collapse else R.string.onboarding_why),
            style = MaterialTheme.typography.labelLarge,
        )
    }

    if (open) {
        Text(
            text = stringResource(body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_WHY_BODY),
        )
    }
}

internal const val TAG_PERMISSION_SCREEN = "permission-screen"
internal const val TAG_PROGRESS = "permission-progress"
internal const val TAG_HEADLINE = "permission-headline"
internal const val TAG_RATIONALE = "permission-rationale"
internal const val TAG_WHY_TOGGLE = "permission-why-toggle"
internal const val TAG_WHY_BODY = "permission-why-body"
internal const val TAG_ALLOW = "permission-allow"
internal const val TAG_SKIP = "permission-skip"

@Composable
private fun OemGuidance(killer: OemBatteryKiller) {
    val guidance = oemGuidanceFor(killer) ?: return

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(TAG_OEM_GUIDANCE),
    ) {
        Text(
            text = stringResource(R.string.onboarding_battery_oem_heading),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(guidance),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

internal const val TAG_OEM_GUIDANCE = "permission-oem-guidance"
