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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.checkyoursenior.guardian.designsystem.GuardianDimens

@Composable
fun OnboardingScaffold(
    @StringRes headline: Int,
    @StringRes nextLabel: Int,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    nextEnabled: Boolean = true,
    @StringRes gateHint: Int? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_SCAFFOLD),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(
            text = stringResource(headline),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(TAG_SCAFFOLD_HEADLINE),
        )

        content()

        if (!nextEnabled && gateHint != null) {
            Text(
                text = stringResource(gateHint),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TAG_GATE_HINT),
            )
        }

        Button(
            onClick = onNext,
            enabled = nextEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_NEXT),
        ) {
            Text(text = stringResource(nextLabel), style = MaterialTheme.typography.labelLarge)
        }

        if (onBack != null) {
            TextButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_BACK),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_back),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

internal const val TAG_SCAFFOLD = "onboarding-scaffold"
internal const val TAG_SCAFFOLD_HEADLINE = "onboarding-headline"
internal const val TAG_NEXT = "onboarding-next"
internal const val TAG_BACK = "onboarding-back"
internal const val TAG_GATE_HINT = "onboarding-gate-hint"
