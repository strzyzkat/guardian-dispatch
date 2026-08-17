package com.checkyoursenior.guardian.feature.incidents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianSelectionMark
import com.checkyoursenior.guardian.designsystem.GuardianWhen
import com.checkyoursenior.guardian.designsystem.LocalGuardianStatusColors
import com.checkyoursenior.guardian.designsystem.StatusPalette
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.service.IncidentHistoryPage
import com.checkyoursenior.guardian.service.IncidentSummary

@Composable
fun IncidentHistoryScreen(
    history: IncidentHistoryPage?,
    unopenable: String?,
    onOpen: (IncidentSummary) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val incidents = history?.incidents.orEmpty()
    var filter by remember { mutableStateOf(IncidentFilter.ALL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_HISTORY),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(stringResource(R.string.incidents_headline), style = MaterialTheme.typography.headlineMedium)

        when {
            history == null -> Unit

            history.unavailable -> Text(
                text = stringResource(R.string.incidents_unavailable),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_UNAVAILABLE),
            )

            incidents.isEmpty() -> Text(
                text = stringResource(R.string.incidents_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_EMPTY),
            )
        }

        val unreadable = history?.unreadableRows ?: 0
        if (unreadable > 0) {
            Text(
                text = pluralStringResource(R.plurals.incidents_unreadable_rows, unreadable, unreadable),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_UNREADABLE),
            )
        }

        if (incidents.distinctBy { it.outcome }.size > 1) {
            FilterGroup(filter) { filter = it }
        }

        val shown = incidents.filter { filter.matches(it.outcome) }

        if (incidents.isNotEmpty() && shown.isEmpty()) {
            Text(
                text = stringResource(R.string.incidents_none_of_that_kind),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_NONE_MATCHING),
            )
        }

        if (unopenable != null) {
            Text(
                text = stringResource(R.string.incidents_could_not_open),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_COULD_NOT_OPEN),
            )
        }

        shown.forEach { incident -> IncidentCard(incident, onOpen) }

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DONE),
        ) {
            Text(stringResource(R.string.incidents_back))
        }
    }
}

@Composable
private fun FilterGroup(selected: IncidentFilter, onSelect: (IncidentFilter) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
    ) {
        IncidentFilter.entries.forEach { option ->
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
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(option) }
                    .testTag(filterTag(option)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
                    horizontalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GuardianSelectionMark(isSelected)
                    Text(text = stringResource(labelFor(option)), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun IncidentCard(incident: IncidentSummary, onOpen: (IncidentSummary) -> Unit) {
    val palette = paletteFor(incident.outcome)
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.container, contentColor = palette.onContainer),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GuardianDimens.MinTouchTarget)
            .clickable { onOpen(incident) }
            .testTag(cardTag(incident.incidentId)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(GuardianDimens.EdgePadding),
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            Text(
                text = stringResource(chipFor(incident.outcome)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag(chipTag(incident.incidentId)),
            )
            Text(
                text = GuardianWhen.formatIncidentAt(incident.detectedAtEpochMillis),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(
                    if (incident.hadLocation) R.string.incidents_had_location else R.string.incidents_no_location,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun paletteFor(outcome: IncidentOutcome): StatusPalette {
    val colors = LocalGuardianStatusColors.current
    return when (outcome) {
        IncidentOutcome.DISPATCHED -> colors.monitoring
        IncidentOutcome.RETRACTED -> colors.monitoring
        IncidentOutcome.CANCELLED -> colors.paused
        IncidentOutcome.COUNTING -> colors.paused
        IncidentOutcome.REFUSED -> colors.degraded
    }
}

internal const val TAG_HISTORY = "incidents"
internal const val TAG_NONE_MATCHING = "incidents-none-matching"
internal const val TAG_EMPTY = "incidents-empty"
internal const val TAG_UNAVAILABLE = "incidents-unavailable"
internal const val TAG_UNREADABLE = "incidents-unreadable"
internal const val TAG_COULD_NOT_OPEN = "incidents-could-not-open"
internal const val TAG_DONE = "incidents-done"

internal fun cardTag(id: String) = "incidents-card-$id"
internal fun filterTag(filter: IncidentFilter) = "incidents-filter-${filter.name}"
internal fun chipTag(id: String) = "incidents-chip-$id"
