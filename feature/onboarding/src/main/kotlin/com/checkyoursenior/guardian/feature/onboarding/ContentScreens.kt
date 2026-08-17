package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianSelectionMark

@Composable
fun WelcomeScreen(onNext: () -> Unit, modifier: Modifier = Modifier) {
    OnboardingScaffold(
        headline = R.string.onboarding_welcome_headline,
        nextLabel = R.string.onboarding_welcome_next,
        onNext = onNext,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.onboarding_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_WELCOME_BODY),
        )
    }
}

@Composable
fun HowItWorksScreen(onNext: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    OnboardingScaffold(
        headline = R.string.onboarding_how_headline,
        nextLabel = R.string.onboarding_next,
        onNext = onNext,
        onBack = onBack,
        modifier = modifier,
    ) {
        listOf(
            R.string.onboarding_how_step_watch,
            R.string.onboarding_how_step_ask,
            R.string.onboarding_how_step_alert,
        ).forEachIndexed { index, step ->
            Text(
                text = stringResource(step),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(howStepTag(index)),
            )
        }
    }
}

@Composable
fun SensitivityScreen(
    selected: SensitivityProfile,
    onSelect: (SensitivityProfile) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OnboardingScaffold(
        headline = R.string.onboarding_sensitivity_headline,
        nextLabel = R.string.onboarding_next,
        onNext = onNext,
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            SensitivityProfile.entries.forEach { profile ->
                SensitivityCard(profile, profile == selected) { onSelect(profile) }
            }
        }
    }
}

@Composable
private fun SensitivityCard(profile: SensitivityProfile, isSelected: Boolean, onSelect: () -> Unit) {
    val copy = sensitivityCopyFor(profile)
    Card(
        colors = if (isSelected) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .testTag(sensitivityTag(profile)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
            horizontalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            GuardianSelectionMark(isSelected)
            Column(verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing / 2)) {
                Text(text = stringResource(copy.first), style = MaterialTheme.typography.titleMedium)
                Text(text = stringResource(copy.second), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun sensitivityCopyFor(profile: SensitivityProfile): Pair<Int, Int> = when (profile) {
    SensitivityProfile.LOW -> R.string.onboarding_profile_low to R.string.onboarding_profile_low_body
    SensitivityProfile.BALANCED ->
        R.string.onboarding_profile_balanced to R.string.onboarding_profile_balanced_body

    SensitivityProfile.HIGH -> R.string.onboarding_profile_high to R.string.onboarding_profile_high_body
    SensitivityProfile.FRAIL -> R.string.onboarding_profile_frail to R.string.onboarding_profile_frail_body
}

internal const val TAG_WELCOME_BODY = "onboarding-welcome-body"

internal fun howStepTag(index: Int) = "onboarding-how-step-$index"

internal fun sensitivityTag(profile: SensitivityProfile) = "onboarding-profile-${profile.name}"
