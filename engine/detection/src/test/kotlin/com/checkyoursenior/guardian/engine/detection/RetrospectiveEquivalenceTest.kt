package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import java.util.Random
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RetrospectiveEquivalenceTest : EngineTestSupport() {
    @Test
    fun vector_10_a_fall_batched_until_the_armed_flush_gives_the_identical_verdict() {
        val stream = humanFall()

        val live = run().verdictOf(stream)
        val batched = run().verdictOf(stream, Delivery.BATCHED_UNTIL_ARMED)

        assertSameVerdict(live, batched, "batched until the ARMED flush")
    }

    @Test
    fun vector_10_a_fall_batched_the_whole_way_through_gives_the_identical_evidence() {
        val stream = humanFall()

        val live = run().verdictOf(stream)
        val batched = run().verdictOf(stream, Delivery.BATCHED)

        assertSameEvidence(live, batched, "batched throughout")
        val lateBy = batched.decidedAtNanos - live.decidedAtNanos
        assertTrue(
            lateBy in 0..DEFAULT_BATCH_NANOS,
            "a never-flushed 1 s batch should delay the verdict by at most one batch window, " +
                "was ${lateBy / 1_000_000} ms",
        )
    }

    @Test
    fun the_impact_to_alarm_budget_is_met_only_because_the_host_flushes_on_escalation() {
        val stream = humanFall()

        val flushed = run().verdictOf(stream, Delivery.BATCHED_UNTIL_ARMED)
        val never = run().verdictOf(stream, Delivery.BATCHED)

        val budgetNanos = 16_500_000_000L
        assertTrue(
            flushed.decidedAtNanos - flushed.impactTimestampNanos <= budgetNanos,
            "impact -> verdict was ${(flushed.decidedAtNanos - flushed.impactTimestampNanos) / 1_000_000} ms",
        )
        assertTrue(
            never.decidedAtNanos - never.impactTimestampNanos > budgetNanos,
            "a never-flushed 1 s FIFO now fits the budget; if that is a real improvement, say so " +
                "in docs/PROGRESS.md and relax Phase 3's flush-on-escalation item",
        )
    }

    @Test
    fun vector_10_the_drop_veto_survives_batching() {
        val stream = deviceDrop()

        val live = run(profile = fastDevice).verdictOf(stream)
        val batched = run(profile = fastDevice).verdictOf(stream, Delivery.BATCHED)

        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, live.suppressionReason)
        assertSameEvidence(live, batched, "a drop batched throughout")
    }

    @Test
    fun vector_10_the_evidence_is_independent_of_the_batch_window() {
        val stream = humanFall()
        val live = run().verdictOf(stream)

        for (windowMillis in listOf(50L, 250L, 1_000L, 3_000L)) {
            val batched = run().verdictOf(
                stream,
                Delivery.BATCHED,
                batchNanos = windowMillis * 1_000_000L,
            )
            assertSameEvidence(live, batched, "a $windowMillis ms batch window")
        }
    }

    @Test
    fun vector_11_arrival_jitter_changes_nothing_at_all() {
        val stream = humanFall()
        val random = Random(11)

        val live = run().verdictOf(stream)
        val jittered = run().verdictOf(stream) { (random.nextDouble() * ARRIVAL_JITTER_NANOS).toLong() }

        assertSameVerdict(live, jittered, "arrival jitter of up to 3 ms")
    }

    @Test
    fun a_two_hundred_millisecond_delivery_stall_delays_the_verdict_and_moves_no_evidence() {
        val stream = humanFall()
        val stallAtNanos = 12_000_000_000L

        val live = run().verdictOf(stream)
        val stalled = run().verdictOf(stream) {
            if (it.timestampNanos >= stallAtNanos) STALL_NANOS else 0L
        }

        assertSameEvidence(live, stalled, "a 200 ms delivery stall")
        val lateBy = stalled.decidedAtNanos - live.decidedAtNanos
        assertTrue(
            lateBy in 0..(STALL_NANOS + EngineConfig().immobilityEvaluationPeriodNanos),
            "a 200 ms stall may cost at most the stall plus one evaluation period, " +
                "was ${lateBy / 1_000_000} ms",
        )
    }

    @Test
    fun vector_11_timestamp_jitter_of_three_milliseconds_does_not_move_the_verdict() {
        val clean = run().verdictOf(humanFall())
        val jittered = run().verdictOf(jitteredHumanFall())

        assertEquals(true, jittered.isFall, jittered.explanation)
        assertEquals(clean.suppressionReason, jittered.suppressionReason)
        assertNear(clean.features.fallConfidence, jittered.features.fallConfidence, 0.02f, "fallConfidence")
        assertNear(clean.features.dropConfidence, jittered.features.dropConfidence, 0.02f, "dropConfidence")
        assertNear(clean.features.impactPeakG, jittered.features.impactPeakG, 0.1f, "impactPeakG")
        assertNear(clean.features.postureChangeDeg, jittered.features.postureChangeDeg, 2f, "postureChangeDeg")
        assertNear(clean.features.immobilityRatio, jittered.features.immobilityRatio, 0.02f, "immobilityRatio")
    }

    @Test
    fun vector_11_timestamp_jitter_does_not_release_the_drop_veto() {
        val stream = signal(rateHz = 2_000, accelNoiseG = 0.002f, jitterNanos = ARRIVAL_JITTER_NANOS) {
            rest(seconds = 4.0)
            freefall(millis = 450, minG = 0.05f)
            impact(
                peakG = 200f,
                pulseMillis = 4,
                reboundPeaks = 2,
                reboundDecay = 0.07f,
                ringingHz = 30.0,
                ringingAmplitudeG = 6f,
                tailMillis = 300,
            )
            tumble(seconds = 0.25, peakRateRadS = 20f)
            tilt(degrees = 90f, overMillis = 150)
            still(seconds = 18.0, respirationG = 0f)
        }

        val jittered = run(profile = fastDevice).verdictOf(stream)

        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, jittered.suppressionReason, jittered.explanation)
        assertTrue(
            jittered.features.dropConfidence >= EngineConfig().dropVetoThreshold,
            "the veto let a jittered drop through: ${jittered.explanation}",
        )
    }

    @Test
    fun vector_11_a_jittered_and_gapped_stream_is_still_delivery_independent() {
        val stream = jitteredHumanFall(gapAtImmobility = true)

        val live = run().verdictOf(stream)
        val batched = run().verdictOf(stream, Delivery.BATCHED)

        assertEquals(true, live.isFall, live.explanation)
        assertSameEvidence(live, batched, "a jittered, gapped stream batched throughout")
    }

    @Test
    fun a_two_hundred_millisecond_hole_in_the_immobility_window_is_not_a_stale_stream() {
        val engine = started()

        engine.play(jitteredHumanFall(gapAtImmobility = true))

        assertEquals(1, falls.size, "rejections: ${rejections.map { it.verdict.explanation }}")
        assertEquals(emptyList(), degradations.map { it.reason })
    }

    private fun jitteredHumanFall(gapAtImmobility: Boolean = false) =
        signal(rateHz = 200, accelNoiseG = 0.004f, jitterNanos = ARRIVAL_JITTER_NANOS) {
            rest(seconds = 3.0)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.12f)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            descend(metres = 1.1f, overMillis = 700)
            still(seconds = 2.0, respirationG = 0.01f)
            if (gapAtImmobility) gap(millis = 200)
            still(seconds = 18.0, respirationG = 0.01f)
        }

    private fun run(
        config: EngineConfig = EngineConfig(),
        profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
    ) = Run(config, profile)

    private class Run(
        private val config: EngineConfig,
        private val profile: DeviceSensorProfile,
    ) : EngineTestSupport() {
        fun verdictOf(
            samples: List<ImuSample>,
            delivery: Delivery = Delivery.LIVE,
            batchNanos: Long = DEFAULT_BATCH_NANOS,
            arrivalDelayNanos: (ImuSample) -> Long = { 0L },
        ): FallVerdict {
            val engine = started(config, profile)
            engine.play(samples, delivery, batchNanos, arrivalDelayNanos = arrivalDelayNanos)

            val verdicts = falls.map { it.verdict } + rejections.map { it.verdict }
            assertEquals(
                1,
                verdicts.size,
                "expected exactly one verdict from $delivery delivery, got " +
                    verdicts.map { it.suppressionReason ?: "FALL" },
            )
            return verdicts.single()
        }
    }

    private fun assertSameEvidence(expected: FallVerdict, actual: FallVerdict, what: String) {
        for ((name, of) in FEATURE_FIELDS) {
            assertEquals(of(expected.features), of(actual.features), "$what: features.$name")
        }
        assertEquals(expected.features, actual.features, "$what: FeatureVector")
        assertEquals(expected.isFall, actual.isFall, "$what: isFall")
        assertEquals(expected.suppressionReason, actual.suppressionReason, "$what: suppressionReason")
        assertEquals(expected.impactTimestampNanos, actual.impactTimestampNanos, "$what: impactTimestampNanos")
        assertEquals(expected.explanation, actual.explanation, "$what: explanation")
    }

    private fun assertSameVerdict(expected: FallVerdict, actual: FallVerdict, what: String) {
        assertSameEvidence(expected, actual, what)
        assertEquals(expected.decidedAtNanos, actual.decidedAtNanos, "$what: decidedAtNanos")
    }

    private fun assertNear(expected: Float, actual: Float, tolerance: Float, what: String) {
        assertTrue(
            abs(actual - expected) <= tolerance,
            "$what: expected $expected +/- $tolerance, was $actual",
        )
    }

    private companion object {
        const val ARRIVAL_JITTER_NANOS = 3_000_000L

        const val STALL_NANOS = 200_000_000L

        val FEATURE_FIELDS: List<Pair<String, (FeatureVector) -> Any>> = listOf(
            "freefallMinG" to { f: FeatureVector -> f.freefallMinG },
            "freefallDurationNanos" to { f: FeatureVector -> f.freefallDurationNanos },
            "freefallDepthRatio" to { f: FeatureVector -> f.freefallDepthRatio },
            "impactPeakG" to { f: FeatureVector -> f.impactPeakG },
            "impactDelayNanos" to { f: FeatureVector -> f.impactDelayNanos },
            "impactPulseWidthNanos" to { f: FeatureVector -> f.impactPulseWidthNanos },
            "impactJerk" to { f: FeatureVector -> f.impactJerk },
            "saturatedSampleCount" to { f: FeatureVector -> f.saturatedSampleCount },
            "impactEnergy" to { f: FeatureVector -> f.impactEnergy },
            "reboundPeakCount" to { f: FeatureVector -> f.reboundPeakCount },
            "highFrequencyRatio" to { f: FeatureVector -> f.highFrequencyRatio },
            "peakAngularRateRadS" to { f: FeatureVector -> f.peakAngularRateRadS },
            "rotationAxisWanderDeg" to { f: FeatureVector -> f.rotationAxisWanderDeg },
            "totalRotationDeg" to { f: FeatureVector -> f.totalRotationDeg },
            "postureChangeDeg" to { f: FeatureVector -> f.postureChangeDeg },
            "pressureDeltaHpa" to { f: FeatureVector -> f.pressureDeltaHpa },
            "altitudeDropM" to { f: FeatureVector -> f.altitudeDropM },
            "pressureRateHpaPerS" to { f: FeatureVector -> f.pressureRateHpaPerS },
            "preFallGaitDetected" to { f: FeatureVector -> f.preFallGaitDetected },
            "preFallStepCount" to { f: FeatureVector -> f.preFallStepCount },
            "postImpactActivityG" to { f: FeatureVector -> f.postImpactActivityG },
            "immobilityRatio" to { f: FeatureVector -> f.immobilityRatio },
            "respirationBandEnergy" to { f: FeatureVector -> f.respirationBandEnergy },
            "fallConfidence" to { f: FeatureVector -> f.fallConfidence },
            "dropConfidence" to { f: FeatureVector -> f.dropConfidence },
        )
    }
}
