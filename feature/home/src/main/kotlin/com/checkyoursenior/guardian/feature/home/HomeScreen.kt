package com.checkyoursenior.guardian.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianStatusIcons
import com.checkyoursenior.guardian.designsystem.GuardianWhen
import com.checkyoursenior.guardian.designsystem.LocalGuardianStatusColors
import com.checkyoursenior.guardian.designsystem.StatusPalette
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker

@Composable
@Suppress("LongParameterList")
fun HomeScreen(
    state: HomeState,
    selfTestBlocker: SelfTestBlocker?,
    onTestAlarm: () -> Unit,
    onResume: () -> Unit,
    onFinishSetup: () -> Unit,
    onManageContacts: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_HOME),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        StatusCard(state)

        Button(
            onClick = onTestAlarm,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_TEST_ALARM),
        ) {
            Text(stringResource(R.string.home_test_alarm))
        }

        if (selfTestBlocker != null) SelfTestNotice(selfTestBlocker)

        if (state.status == HomeStatus.PAUSED) {
            Button(
                onClick = onResume,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_RESUME),
            ) {
                Text(stringResource(R.string.home_resume))
            }
        }

        OutlinedButton(
            onClick = onManageContacts,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_CONTACTS),
        ) {
            Text(stringResource(R.string.home_contacts))
        }

        OutlinedButton(
            onClick = onHistory,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_HISTORY),
        ) {
            Text(stringResource(R.string.home_history))
        }

        OutlinedButton(
            onClick = onSettings,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_SETTINGS),
        ) {
            Text(stringResource(R.string.home_settings))
        }

        if (state.gaps.isNotEmpty()) {
            OutlinedButton(
                onClick = onFinishSetup,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_FINISH_SETUP),
            ) {
                Text(stringResource(R.string.home_finish_setup))
            }
        }
    }
}

@Composable
private fun SelfTestNotice(blocker: SelfTestBlocker) {
    Text(
        text = stringResource(sentenceFor(blocker)),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(TAG_SELF_TEST_NOTICE),
    )
}

@Composable
private fun StatusCard(state: HomeState) {
    val palette = paletteFor(state.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.container, contentColor = palette.onContainer),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag(TAG_STATUS_CARD),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(GuardianDimens.EdgePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            Icon(
                imageVector = iconFor(state.status),
                contentDescription = stringResource(iconLabelFor(state.status)),
                modifier = Modifier.size(GuardianDimens.StatusIconSize),
            )
            Text(
                text = stringResource(headlineFor(state.status)),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(TAG_HEADLINE),
            )
            SubLines(state)
        }
    }
}

@Composable
private fun SubLines(state: HomeState) {
    when {
        state.status == HomeStatus.PAUSED -> SubLine(stringResource(R.string.home_paused_sub))
        state.reason != null -> SubLine(stringResource(sentenceFor(state.reason)))
        else -> {
            SubLine(lastCheckSentence(state))
            SubLine(batterySentence(state))
        }
    }
}

@Composable
private fun SubLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(TAG_SUB_LINE),
    )
}

@Composable
private fun lastCheckSentence(state: HomeState): String {
    val at = state.lastSelfTestAtEpochMillis ?: return stringResource(R.string.home_last_check_never)
    return stringResource(R.string.home_last_check, GuardianWhen.formatCheckedAt(at))
}

@Composable
private fun batterySentence(state: HomeState): String {
    val drain = state.batteryDrainPercentPerHour ?: return stringResource(R.string.home_battery_unknown)
    return stringResource(R.string.home_battery, formatPercent(drain))
}

@Composable
private fun paletteFor(status: HomeStatus): StatusPalette {
    val colors = LocalGuardianStatusColors.current
    return when (status) {
        HomeStatus.MONITORING -> colors.monitoring
        HomeStatus.PAUSED -> colors.paused
        HomeStatus.DEGRADED -> colors.degraded
        HomeStatus.PROBLEM -> colors.problem
    }
}

internal fun iconFor(status: HomeStatus): ImageVector = when (status) {
    HomeStatus.MONITORING -> GuardianStatusIcons.ShieldCheck
    HomeStatus.PAUSED -> GuardianStatusIcons.Pause
    HomeStatus.DEGRADED -> GuardianStatusIcons.ShieldAlert
    HomeStatus.PROBLEM -> Icons.Default.Warning
}

internal const val TAG_HOME = "home"
internal const val TAG_STATUS_CARD = "home-status-card"
internal const val TAG_HEADLINE = "home-headline"
internal const val TAG_SUB_LINE = "home-sub-line"
internal const val TAG_TEST_ALARM = "home-test-alarm"
internal const val TAG_SELF_TEST_NOTICE = "home-self-test-notice"
internal const val TAG_RESUME = "home-resume"
internal const val TAG_FINISH_SETUP = "home-finish-setup"
internal const val TAG_CONTACTS = "home-contacts"
internal const val TAG_HISTORY = "home-history"
internal const val TAG_SETTINGS = "home-settings"
