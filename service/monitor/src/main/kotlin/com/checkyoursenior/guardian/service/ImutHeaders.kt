package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.CONTRACT_VERSION
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer
import com.checkyoursenior.guardian.model.trace.ImutApp
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutDevice
import com.checkyoursenior.guardian.model.trace.ImutEvent
import com.checkyoursenior.guardian.model.trace.ImutEventType
import com.checkyoursenior.guardian.model.trace.ImutExpectation
import com.checkyoursenior.guardian.model.trace.ImutHeader
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import com.checkyoursenior.guardian.model.trace.ImutSensorSpec
import java.util.Locale

data class TraceCapture(
    val samples: List<ImuSample>,
    val profile: DeviceSensorProfile,
    val sensitivityProfile: SensitivityProfile,
    val achievedRateHz: Float,
) {
    companion object {
        const val UNMEASURED_RATE_HZ: Float = -1f

        val EMPTY = TraceCapture(
            samples = emptyList(),
            profile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
            sensitivityProfile = SensitivityProfile.BALANCED,
            achievedRateHz = UNMEASURED_RATE_HZ,
        )
    }
}

fun interface IncidentTraceSource {
    fun capture(centreNanos: Long): TraceCapture

    companion object {
        val None: IncidentTraceSource = IncidentTraceSource { TraceCapture.EMPTY }

        const val HALF_WINDOW_NANOS: Long = 15_000_000_000L
    }
}

object ImutHeaders {
    fun forIncident(
        incidentId: String,
        verdict: FallVerdict,
        outcome: IncidentOutcome,
        capture: TraceCapture,
        generator: String,
        answer: FalseAlarmAnswer,
    ): ImutHeader {
        val traceClass = traceClassFor(outcome, answer)
        return header(
            incidentId = incidentId,
            verdict = verdict,
            capture = capture,
            generator = generator,
            label = outcome.name,
            traceClass = traceClass,
            expect = ImutExpectation(
                outcome = if (traceClass == ImutClass.FALSE_POSITIVE) ImutOutcome.NO_ALARM else ImutOutcome.ALARM,
                reason = null,
            ),
        )
    }

    private fun traceClassFor(outcome: IncidentOutcome, answer: FalseAlarmAnswer): ImutClass = when {
        outcome == IncidentOutcome.RETRACTED -> ImutClass.FALSE_POSITIVE
        outcome != IncidentOutcome.CANCELLED -> ImutClass.FALL
        answer == FalseAlarmAnswer.FALSE_ALARM -> ImutClass.FALSE_POSITIVE
        answer == FalseAlarmAnswer.REAL_FALL -> ImutClass.FALL
        else -> ImutClass.UNKNOWN
    }

    fun forSuppressedDrop(
        incidentId: String,
        verdict: FallVerdict,
        capture: TraceCapture,
        generator: String,
    ): ImutHeader = header(
        incidentId = incidentId,
        verdict = verdict,
        capture = capture,
        generator = generator,
        label = verdict.suppressionReason?.name ?: SUPPRESSED,
        traceClass = ImutClass.DROP,
        expect = ImutExpectation(ImutOutcome.NO_ALARM, verdict.suppressionReason),
    )

    @Suppress("LongParameterList")
    private fun header(
        incidentId: String,
        verdict: FallVerdict,
        capture: TraceCapture,
        generator: String,
        label: String,
        traceClass: ImutClass,
        expect: ImutExpectation,
    ): ImutHeader {
        val samples = capture.samples
        return ImutHeader(
            id = incidentId,
            label = label,
            traceClass = traceClass,
            generator = generator,
            contract = CONTRACT_VERSION,
            t0Nanos = centreOf(verdict),
            durationNanos = samples.firstOrNull()
                ?.let { first -> samples.last().timestampNanos - first.timestampNanos }
                ?: 0L,
            channels = capture.profile.sensors.map { it.channel },
            device = ImutDevice(
                id = capture.profile.id,
                sensors = capture.profile.sensors.map(::toSpec),
            ),
            events = eventsFor(verdict),
            expect = expect,
            app = ImutApp(
                verdict = if (verdict.isFall) FALL else verdict.suppressionReason?.name ?: SUPPRESSED,
                fallConfidence = verdict.features.fallConfidence.finiteOrUnmeasured(),
                dropConfidence = verdict.features.dropConfidence.finiteOrUnmeasured(),
                explanation = verdict.explanation,
                profile = capture.sensitivityProfile.name,
                achievedRateHz = capture.achievedRateHz.finiteOrUnmeasured(),
            ),
        )
    }

    fun centreOf(verdict: FallVerdict): Long =
        if (verdict.impactTimestampNanos < 0) verdict.decidedAtNanos else verdict.impactTimestampNanos

    private fun eventsFor(verdict: FallVerdict): List<ImutEvent> {
        val impactNanos = verdict.impactTimestampNanos
        if (impactNanos < 0) return emptyList()
        val features = verdict.features
        val events = mutableListOf<ImutEvent>()
        if (features.impactDelayNanos >= 0) {
            val freefallEndNanos = impactNanos - features.impactDelayNanos
            if (features.freefallDurationNanos >= 0) {
                events += ImutEvent(freefallEndNanos - features.freefallDurationNanos, ImutEventType.FREEFALL_START)
            }
            events += ImutEvent(freefallEndNanos, ImutEventType.FREEFALL_END)
        }
        events += ImutEvent(
            timestampNanos = impactNanos,
            type = ImutEventType.IMPACT,
            note = features.impactPeakG.takeIf { it.isFinite() }?.let { String.format(Locale.ROOT, PEAK_NOTE, it) },
        )
        return events
    }

    private fun toSpec(spec: SensorSpec): ImutSensorSpec = ImutSensorSpec(
        channel = spec.channel,
        maxRange = spec.maxRange.finiteOrUnmeasured(),
        resolution = spec.resolution.finiteOrUnmeasured(),
        maxRateHz = spec.maxRateHz.finiteOrUnmeasured(),
        fifoMaxEventCount = spec.fifoMaxEventCount,
        noiseSigma = spec.noiseSigma.finiteOrUnmeasured(),
        isWakeUpSensor = spec.isWakeUpSensor,
    )

    private fun Float.finiteOrUnmeasured(): Float = if (isFinite()) this else TraceCapture.UNMEASURED_RATE_HZ

    private const val FALL = "FALL"

    private const val SUPPRESSED = "SUPPRESSED"

    private const val PEAK_NOTE = "peak %.1fg"
}
