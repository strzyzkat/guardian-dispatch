package com.checkyoursenior.guardian.feature.diagnostics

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianWhen
import com.checkyoursenior.guardian.service.DiagnosticsSnapshot
import com.checkyoursenior.guardian.service.PowerSnapshot
import com.checkyoursenior.guardian.service.RejectionSummary
import com.checkyoursenior.guardian.service.SensingHealth
import com.checkyoursenior.guardian.service.SensitivityStatus
import com.checkyoursenior.guardian.service.SensorHealth

@Composable
fun DiagnosticsScreen(
    snapshot: DiagnosticsSnapshot,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_DIAGNOSTICS),
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(stringResource(R.string.diagnostics_headline), style = MaterialTheme.typography.headlineMedium)

        Text(
            text = stringResource(
                if (snapshot.running) R.string.diagnostics_running else R.string.diagnostics_not_running,
            ),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag(if (snapshot.running) TAG_RUNNING else TAG_NOT_RUNNING),
        )
        snapshot.engineState?.let { state ->
            Row(stringResource(R.string.diagnostics_engine_state), state.name, TAG_ENGINE_STATE)
        }
        snapshot.sensitivity?.let { Sensitivity(it) }

        snapshot.diagnostic?.let { LastReport(it) }

        Sensors(snapshot.sensors)
        snapshot.sensing?.let { Stream(it, snapshot.power) }
        snapshot.power?.let { Tiers(it) }
        snapshot.power?.let { Counters(it) }
        Failures(snapshot)
        RefusedFalls(snapshot)
        Rejections(snapshot)

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_DONE),
        ) {
            Text(stringResource(R.string.diagnostics_back))
        }
    }
}

@Composable
private fun Sensitivity(sensitivity: SensitivityStatus) {
    Row(
        label = stringResource(R.string.diagnostics_sensitivity),
        value = sensitivity.effective.name,
        tag = TAG_SENSITIVITY,
    )
    if (sensitivity.clamped) {
        Text(
            text = stringResource(R.string.diagnostics_sensitivity_clamped, sensitivity.chosen.name),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag(TAG_SENSITIVITY_CLAMPED),
        )
    }
}

@Composable
private fun Sensors(sensors: List<SensorHealth>) {
    Section(R.string.diagnostics_sensors) {
        sensors.forEach { sensor ->
            Row(
                label = stringResource(labelFor(sensor.channel)),
                value = if (sensor.present) {
                    stringResource(R.string.diagnostics_rate, hz(sensor.achievedRateHz), hz(sensor.maxRangeHz))
                } else {
                    stringResource(R.string.diagnostics_absent)
                },
                tag = sensorTag(sensor.channel.name),
            )
        }
    }
}

@Composable
private fun LastReport(diagnostic: String) {
    Section(R.string.diagnostics_last_report) {
        Text(
            text = diagnostic,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag(TAG_LAST_REPORT),
        )
    }
}

@Composable
private fun Stream(sensing: SensingHealth, power: PowerSnapshot?) {
    Section(R.string.diagnostics_stream) {
        Row(
            stringResource(R.string.diagnostics_delivered),
            stringResource(
                R.string.diagnostics_delivered_value,
                count(sensing.samplesDelivered),
                count(power?.samplesProcessed),
            ),
            TAG_DELIVERED,
        )
        Row(
            stringResource(R.string.diagnostics_batching),
            stringResource(if (sensing.batchingEnabled) R.string.diagnostics_yes else R.string.diagnostics_no),
            TAG_BATCHING,
        )
        Row(stringResource(R.string.diagnostics_out_of_order), count(sensing.outOfOrderCount), TAG_OUT_OF_ORDER)
        Row(stringResource(R.string.diagnostics_clock_resyncs), count(sensing.clockResyncCount), TAG_CLOCK_RESYNCS)
        Row(
            stringResource(R.string.diagnostics_clock_offset),
            signedMillis(sensing.clockOffsetNanos),
            TAG_CLOCK_OFFSET,
        )
        Row(
            stringResource(R.string.diagnostics_escalation_latency),
            stringResource(
                R.string.diagnostics_escalation_latency_value,
                millis(sensing.lastEscalationLatencyNanos),
                millis(sensing.p95EscalationLatencyNanos),
            ),
            TAG_ESCALATION_LATENCY,
        )
        Row(
            stringResource(R.string.diagnostics_escalations),
            stringResource(
                R.string.diagnostics_escalations_value,
                count(sensing.escalationsObserved),
                count(sensing.escalationsNotObserved),
            ),
            TAG_ESCALATIONS,
        )
    }
}

@Composable
private fun Tiers(power: PowerSnapshot) {
    Section(R.string.diagnostics_tiers) {
        Row(
            stringResource(R.string.diagnostics_window),
            pluralStringResource(R.plurals.diagnostics_days, power.windowDays, power.windowDays),
            TAG_WINDOW,
        )
        SamplingTier.entries.forEach { tier ->
            Row(
                label = stringResource(labelFor(tier)),
                value = hours(power.tierNanos[tier] ?: 0L),
                tag = tierTag(tier.name),
            )
        }
    }
}

@Composable
private fun Counters(power: PowerSnapshot) {
    Section(R.string.diagnostics_counters) {
        Row(stringResource(R.string.diagnostics_samples), count(power.samplesProcessed), TAG_SAMPLES)
        Row(stringResource(R.string.diagnostics_dropped), count(power.droppedSamples), TAG_DROPPED)
        Row(stringResource(R.string.diagnostics_batches), count(power.batchDeliveries), TAG_BATCHES)
        Row(stringResource(R.string.diagnostics_batch_size), batchSizes(power), TAG_BATCH_SIZE)
        Row(stringResource(R.string.diagnostics_firings), count(power.schedulerFirings), TAG_FIRINGS)
        Row(stringResource(R.string.diagnostics_wakeups), count(power.estimatedWakeups), TAG_WAKEUPS)
        Row(stringResource(R.string.diagnostics_drain), percent(power.batteryDrainPercentPerHour), TAG_DRAIN)
    }
}

@Composable
private fun RefusedFalls(snapshot: DiagnosticsSnapshot) {
    val refusals = snapshot.refusedFalls
    Section(R.string.diagnostics_refused) {
        if (snapshot.refusedFallsUnavailable) {
            Text(
                text = stringResource(R.string.diagnostics_refused_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_REFUSED_UNAVAILABLE),
            )
        } else if (refusals.isEmpty()) {
            Text(
                text = stringResource(R.string.diagnostics_refused_none),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_REFUSED_NONE),
            )
        }
        refusals.forEachIndexed { index, refusal ->
            Row(
                label = stringResource(R.string.diagnostics_refused_row, refusal.incidentId),
                value = stringResource(
                    R.string.diagnostics_refused_value,
                    refusal.reason?.name ?: stringResource(R.string.diagnostics_reason_unrecorded),
                    refusal.liveIncidentId,
                ) + if (refusal.hasVerdict) "" else stringResource(R.string.diagnostics_refused_no_verdict),
                tag = refusedTag(index),
            )
        }
    }
}

@Composable
private fun Rejections(snapshot: DiagnosticsSnapshot) {
    Section(R.string.diagnostics_rejections) {
        if (snapshot.rejectionsUnavailable) {
            Text(
                text = stringResource(R.string.diagnostics_rejections_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_REJECTIONS_UNAVAILABLE),
            )
            return@Section
        }
        if (snapshot.rejections.isEmpty()) {
            Text(
                text = stringResource(R.string.diagnostics_rejections_none),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_REJECTIONS_NONE),
            )
        }
        snapshot.rejections.forEachIndexed { index, rejection -> Rejection(index, rejection) }
    }
}

@Composable
private fun Rejection(index: Int, rejection: RejectionSummary) {
    Card(modifier = Modifier.fillMaxWidth().testTag(rejectionTag(index))) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
            verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
        ) {
            Text(
                text = stringResource(
                    R.string.diagnostics_rejection_head,
                    GuardianWhen.formatIncidentAt(rejection.rejectedAtEpochMillis),
                    rejection.reason?.name ?: stringResource(R.string.diagnostics_reason_unrecorded),
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    R.string.diagnostics_rejection_confidence,
                    ratio(rejection.fallConfidence),
                    ratio(rejection.dropConfidence),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(text = rejection.explanation, style = MaterialTheme.typography.bodySmall)
            if (rejection.hasTrace) {
                Text(
                    text = stringResource(R.string.diagnostics_rejection_trace),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(traceTag(index)),
                )
            }
        }
    }
}

@Composable
private fun Failures(snapshot: DiagnosticsSnapshot) {
    Section(R.string.diagnostics_failures) {
        Row(
            stringResource(R.string.diagnostics_components_asked),
            snapshot.componentsReporting.toString(),
            TAG_COMPONENTS_ASKED,
        )
        if (snapshot.failures.isEmpty()) {
            Text(
                text = stringResource(R.string.diagnostics_failures_none),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(TAG_FAILURES_NONE),
            )
        }
        snapshot.failures.forEachIndexed { index, failure ->
            Card(modifier = Modifier.fillMaxWidth().testTag(failureTag(index))) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(GuardianDimens.EdgePadding),
                    verticalArrangement = Arrangement.spacedBy(GuardianDimens.MinSpacing),
                ) {
                    Text(text = failure.component, style = MaterialTheme.typography.titleSmall)
                    Text(text = failure.failure, style = MaterialTheme.typography.bodySmall)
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

@Composable
private fun Row(label: String, value: String, tag: String) {
    Text(
        text = stringResource(R.string.diagnostics_row, label, value),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag(tag),
    )
}

internal const val TAG_DIAGNOSTICS = "diagnostics"
internal const val TAG_COMPONENTS_ASKED = "diagnostics-components-asked"
internal const val TAG_FAILURES_NONE = "diagnostics-failures-none"
internal const val TAG_RUNNING = "diagnostics-running"
internal const val TAG_NOT_RUNNING = "diagnostics-not-running"
internal const val TAG_ENGINE_STATE = "diagnostics-engine-state"
internal const val TAG_SENSITIVITY = "diagnostics-sensitivity"
internal const val TAG_SENSITIVITY_CLAMPED = "diagnostics-sensitivity-clamped"
internal const val TAG_LAST_REPORT = "diagnostics-last-report"
internal const val TAG_WINDOW = "diagnostics-window"
internal const val TAG_DELIVERED = "diagnostics-delivered"
internal const val TAG_BATCHING = "diagnostics-batching"
internal const val TAG_OUT_OF_ORDER = "diagnostics-out-of-order"
internal const val TAG_CLOCK_RESYNCS = "diagnostics-clock-resyncs"
internal const val TAG_CLOCK_OFFSET = "diagnostics-clock-offset"
internal const val TAG_ESCALATION_LATENCY = "diagnostics-escalation-latency"
internal const val TAG_ESCALATIONS = "diagnostics-escalations"
internal const val TAG_SAMPLES = "diagnostics-samples"
internal const val TAG_DROPPED = "diagnostics-dropped"
internal const val TAG_BATCHES = "diagnostics-batches"
internal const val TAG_BATCH_SIZE = "diagnostics-batch-size"
internal const val TAG_FIRINGS = "diagnostics-firings"
internal const val TAG_WAKEUPS = "diagnostics-wakeups"
internal const val TAG_DRAIN = "diagnostics-drain"
internal const val TAG_REFUSED_NONE = "diagnostics-refused-none"
internal const val TAG_REFUSED_UNAVAILABLE = "diagnostics-refused-unavailable"
internal const val TAG_REJECTIONS_UNAVAILABLE = "diagnostics-rejections-unavailable"
internal const val TAG_REJECTIONS_NONE = "diagnostics-rejections-none"
internal const val TAG_DONE = "diagnostics-done"

internal fun sensorTag(channel: String) = "diagnostics-sensor-$channel"
internal fun tierTag(tier: String) = "diagnostics-tier-$tier"
internal fun rejectionTag(index: Int) = "diagnostics-rejection-$index"
internal fun failureTag(index: Int) = "diagnostics-failure-$index"
internal fun refusedTag(index: Int) = "diagnostics-refused-$index"
internal fun traceTag(index: Int) = "diagnostics-trace-$index"
