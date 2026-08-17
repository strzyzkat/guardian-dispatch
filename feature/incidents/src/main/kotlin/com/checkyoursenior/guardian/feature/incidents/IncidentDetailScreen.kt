package com.checkyoursenior.guardian.feature.incidents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianWhen
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.service.DispatchAttemptSummary
import com.checkyoursenior.guardian.service.IncidentDetail
import java.util.Locale

@Composable
fun IncidentDetailScreen(
    detail: IncidentDetail,
    onShowOnMap: (GeoFix) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_DETAIL),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(
            text = stringResource(R.string.incidents_detail_headline),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(chipFor(detail.summary.outcome)),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = GuardianWhen.formatIncidentAt(detail.summary.detectedAtEpochMillis),
            style = MaterialTheme.typography.bodyLarge,
        )

        Explanation(detail)
        Location(detail.location, onShowOnMap)
        Attempts(detail.attempts, detail.attemptsUnavailable)

        Text(
            text = stringResource(R.string.incidents_detail_battery, detail.batteryPercent),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (detail.tracePath != null) {
            Text(
                text = stringResource(R.string.incidents_detail_has_trace),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_TRACE),
            )
        }

        OutlinedButton(
            onClick = onExport,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_EXPORT),
        ) {
            Text(stringResource(R.string.incidents_detail_export))
        }

        Button(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DETAIL_BACK),
        ) {
            Text(stringResource(R.string.incidents_back))
        }
    }
}

@Composable
private fun Explanation(detail: IncidentDetail) {
    Section(R.string.incidents_detail_headline_why) {
        if (detail.story.isEmpty()) {
            Text(
                text = stringResource(R.string.incidents_detail_no_story),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_NO_STORY),
            )
        }
        detail.story.forEach { fact ->
            Text(
                text = sentence(fact),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(factTag(fact.kind)),
            )
        }
    }
}

@Composable
private fun Location(fix: GeoFix?, onShowOnMap: (GeoFix) -> Unit) {
    Section(R.string.incidents_detail_headline_where) {
        if (fix == null) {
            Text(
                text = stringResource(R.string.incidents_no_location),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@Section
        }
        Text(
            text = stringResource(
                if (fix.isStale) {
                    R.string.incidents_detail_location_last_known
                } else {
                    R.string.incidents_detail_location
                },
                String.format(Locale.ROOT, "%.5f, %.5f", fix.latitude, fix.longitude),
                fix.accuracyMetres.toInt(),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        OutlinedButton(
            onClick = { onShowOnMap(fix) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_MAP),
        ) {
            Text(stringResource(R.string.incidents_detail_show_on_map))
        }
    }
}

@Composable
private fun Attempts(attempts: List<DispatchAttemptSummary>, unavailable: Boolean) {
    Section(R.string.incidents_detail_attempts) {
        if (unavailable) {
            Text(
                text = stringResource(R.string.incidents_detail_attempts_unavailable),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_ATTEMPTS_UNAVAILABLE),
            )
        } else if (attempts.isEmpty()) {
            Text(
                text = stringResource(R.string.incidents_detail_no_attempts),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(TAG_NO_ATTEMPTS),
            )
        }
        attempts.forEachIndexed { index, attempt ->
            Card(modifier = Modifier.fillMaxWidth().testTag(attemptTag(index))) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
                    verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                ) {
                    Text(
                        text = stringResource(sentenceFor(attempt.reason), attempt.contactName),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (attempt.attemptNumber > FIRST_ATTEMPT) {
                        Text(
                            text = stringResource(R.string.incidents_detail_retry, attempt.attemptNumber),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(headline: Int, content: @Composable () -> Unit) {
    Text(text = stringResource(headline), style = MaterialTheme.typography.titleLarge)
    Column(verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing)) { content() }
}

private const val FIRST_ATTEMPT = 1

internal const val TAG_DETAIL = "incident-detail"
internal const val TAG_NO_STORY = "incident-detail-no-story"
internal const val TAG_NO_ATTEMPTS = "incident-detail-no-attempts"
internal const val TAG_ATTEMPTS_UNAVAILABLE = "incident-detail-attempts-unavailable"
internal const val TAG_MAP = "incident-detail-map"
internal const val TAG_EXPORT = "incident-detail-export"
internal const val TAG_TRACE = "incident-detail-trace"
internal const val TAG_DETAIL_BACK = "incident-detail-back"

internal fun attemptTag(index: Int) = "incident-detail-attempt-$index"
internal fun factTag(kind: FallFactKind) = "incident-detail-fact-${kind.name}"
