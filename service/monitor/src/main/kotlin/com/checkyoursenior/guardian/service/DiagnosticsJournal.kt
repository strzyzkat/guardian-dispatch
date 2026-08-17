package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.RejectionRepository
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.suppressionReasonOrNull
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.sensing.SensingDiagnostics

interface DiagnosticsJournal {
    suspend fun snapshot(rejections: Int = RejectedCandidateEntity.RETAINED_ROWS): DiagnosticsSnapshot

    object None : DiagnosticsJournal {
        override suspend fun snapshot(rejections: Int): DiagnosticsSnapshot = DiagnosticsSnapshot()
    }
}

data class DiagnosticsSnapshot(
    val running: Boolean = false,
    val engineState: EngineState? = null,
    val sensitivity: SensitivityStatus? = null,
    val sensors: List<SensorHealth> = emptyList(),
    val sensing: SensingHealth? = null,
    val diagnostic: String? = null,
    val power: PowerSnapshot? = null,
    val rejections: List<RejectionSummary> = emptyList(),
    val refusedFalls: List<RefusedFallSummary> = emptyList(),
    val rejectionsUnavailable: Boolean = false,
    val refusedFallsUnavailable: Boolean = false,
    val failures: List<ComponentFailure> = emptyList(),
    val componentsReporting: Int = 0,
)

data class SensitivityStatus(
    val chosen: SensitivityProfile,
    val effective: SensitivityProfile,
) {
    val clamped: Boolean get() = chosen != effective
}

data class ComponentFailure(
    val component: String,
    val failure: String,
)

data class SensorHealth(
    val channel: SensorChannel,
    val present: Boolean,
    val achievedRateHz: Float,
    val maxRangeHz: Float,
)

data class SensingHealth(
    val samplesDelivered: Long,
    val batchingEnabled: Boolean,
    val outOfOrderCount: Long,
    val clockResyncCount: Long,
    val clockOffsetNanos: Long?,
    val lastEscalationLatencyNanos: Long,
    val p95EscalationLatencyNanos: Long,
    val escalationsObserved: Long,
    val escalationsNotObserved: Long,
)

data class RefusedFallSummary(
    val incidentId: String,
    val liveIncidentId: String,
    val reason: RefusalReason?,
    val hasVerdict: Boolean,
)

data class RejectionSummary(
    val rejectedAtEpochMillis: Long,
    val reason: SuppressionReason?,
    val explanation: String,
    val fallConfidence: Float,
    val dropConfidence: Float,
    val hasTrace: Boolean,
)

internal data class EngineDiagnostics(
    val profile: DeviceSensorProfile,
    val sensing: SensingDiagnostics?,
    val power: PowerSnapshot,
    val engineState: EngineState?,
    val sensitivity: SensitivityStatus,
)

class GuardianDiagnosticsJournal(
    private val host: EngineHost,
    private val rejections: RejectionRepository,
    private val incidents: IncidentRepository,
    private val components: Set<@JvmSuppressWildcards DiagnosedComponent> = emptySet(),
    private val refusedFalls: RefusedFallLog,
) : DiagnosticsJournal {
    override suspend fun snapshot(rejections: Int): DiagnosticsSnapshot {
        val engine = host.awaitDiagnostics()
        val rows = this.rejections.newest(rejections)
        val durableRefusals = incidents
            .newestWithOutcome(IncidentOutcome.REFUSED.name, MAX_REFUSED_FALLS_SHOWN)
            ?.map { it.toRefusedSummary() }
            ?.reversed()
        return DiagnosticsSnapshot(
            running = engine != null,
            engineState = engine?.engineState,
            sensitivity = engine?.sensitivity,
            sensors = engine?.let { sensorHealth(it) }.orEmpty(),
            sensing = engine?.sensing?.toHealth(),
            diagnostic = host.state.value.diagnostic,
            power = engine?.power,
            rejections = rows.orEmpty().map { it.toSummary() },
            refusedFalls = durableRefusals.orEmpty()
                .let { it + refusalsOnlyInMemory(it) }
                .takeLast(MAX_REFUSED_FALLS_SHOWN),
            refusedFallsUnavailable = durableRefusals == null,
            rejectionsUnavailable = rows == null,
            failures = components
                .mapNotNull { component ->
                    component.diagnosticFailure?.let { ComponentFailure(component.diagnosticName, it) }
                }
                .sortedBy { it.component },
            componentsReporting = components.size,
        )
    }

    private fun IncidentEntity.toRefusedSummary() = RefusedFallSummary(
        incidentId = incidentId,
        liveIncidentId = liveIncidentId.orEmpty(),
        reason = liveRefusalReason(),
        hasVerdict = true,
    )

    private fun IncidentEntity.liveRefusalReason(): RefusalReason? =
        refusalReason?.let { stored -> RefusalReason.entries.firstOrNull { it.name == stored } }

    private fun refusalsOnlyInMemory(durable: List<RefusedFallSummary>): List<RefusedFallSummary> {
        val recorded = durable.mapTo(mutableSetOf()) { it.incidentId }
        return refusedFalls.refusals
            .filterNot { it.refusal.incidentId in recorded }
            .map { it.toSummary() }
    }

    private fun RefusedFall.toSummary() = RefusedFallSummary(
        incidentId = refusal.incidentId,
        liveIncidentId = refusal.liveIncidentId,
        reason = refusal.reason,
        hasVerdict = verdict != null,
    )

    private fun SensingDiagnostics.toHealth() = SensingHealth(
        samplesDelivered = samplesDelivered,
        batchingEnabled = batchingEnabled,
        outOfOrderCount = outOfOrderCount,
        clockResyncCount = clockResyncCount,
        clockOffsetNanos = clockOffsetNanos.takeIf { clockEstablished },
        lastEscalationLatencyNanos = lastEscalationLatencyNanos,
        p95EscalationLatencyNanos = p95EscalationLatencyNanos,
        escalationsObserved = escalationsObserved,
        escalationsNotObserved = escalationsNotObserved,
    )

    private fun sensorHealth(engine: EngineDiagnostics): List<SensorHealth> =
        DIAGNOSED_CHANNELS.map { channel ->
            val spec = engine.profile.spec(channel)
            SensorHealth(
                channel = channel,
                present = spec != null,
                achievedRateHz = engine.sensing?.achievedRateHz?.get(channel) ?: Float.NaN,
                maxRangeHz = spec?.maxRateHz ?: Float.NaN,
            )
        }

    private fun RejectedCandidateEntity.toSummary() = RejectionSummary(
        rejectedAtEpochMillis = rejectedAtEpochMillis,
        reason = suppressionReasonOrNull(),
        explanation = verdict.explanation,
        fallConfidence = verdict.features.fallConfidence,
        dropConfidence = verdict.features.dropConfidence,
        hasTrace = tracePath != null,
    )

    companion object {
        const val MAX_REFUSED_FALLS_SHOWN: Int = 20

        private val DIAGNOSED_CHANNELS = listOf(
            SensorChannel.ACCELEROMETER,
            SensorChannel.GYROSCOPE,
            SensorChannel.PRESSURE,
        )
    }
}

internal val DIAGNOSED_TIERS: List<SamplingTier> = listOf(
    SamplingTier.ARMED,
    SamplingTier.VIGILANT,
    SamplingTier.DORMANT,
)
