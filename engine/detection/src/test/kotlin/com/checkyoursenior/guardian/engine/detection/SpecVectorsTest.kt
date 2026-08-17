package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpecVectorsTest : EngineTestSupport() {
    @Test
    fun vector_1_ten_seconds_at_rest_produces_no_candidate() {
        val engine = started()

        engine.play(signal(rateHz = 100, accelNoiseG = 0.01f) { rest(seconds = 10.0) })

        assertNoCandidate(1, "rest 10 s @100 Hz")
        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(listOf(SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun vector_2_a_thirty_g_two_millisecond_drop_is_stopped_by_confidence_not_by_the_veto() {
        val engine = started(profile = fastDevice)

        engine.play(specVector2Drop())

        val verdict = rejections.single().verdict
        record(2, verdict)
        assertTrue(falls.isEmpty(), "a dropped phone alarmed")
        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason, verdict.explanation)
        assertEquals(0.64f, verdict.features.dropConfidence, 0.03f, verdict.explanation)
        assertTrue(verdict.features.reboundPeakCount > 0, "the bounces went unseen")
        assertNear(2_000_000L, verdict.features.impactPulseWidthNanos, 2_000_000L, "pulse width")
        assertTrue(verdict.features.saturatedSampleCount in 1..7, "sat ${verdict.features.saturatedSampleCount}")
    }

    @Test
    fun `a rigid drop on tile is vetoed once it saturates deeply enough`() {
        val engine = started(profile = fastDevice)

        engine.play(deviceDrop())

        val verdict = rejections.single().verdict
        record(2, verdict)
        assertTrue(falls.isEmpty())
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, verdict.suppressionReason, verdict.explanation)
        assertTrue(
            verdict.features.dropConfidence >= EngineConfig().dropVetoThreshold,
            "drop ${verdict.features.dropConfidence}",
        )
        assertTrue(
            verdict.features.impactPulseWidthNanos < EngineConfig().scoring.rigidPulseNanos,
            "pulse width ${verdict.features.impactPulseWidthNanos / 1_000_000} ms",
        )
    }

    @Test
    fun `vector 3 a human fall with every channel corroborating is a fall`() {
        val engine = started()

        engine.play(humanFall())

        val verdict = falls.single().verdict
        record(3, verdict)
        assertTrue(verdict.isFall)
        assertEquals(null, verdict.suppressionReason)

        assertVector3Features(verdict.features)
        assertEquals(0.13f, verdict.features.pressureDeltaHpa, 0.02f)
    }

    @Test
    fun vector_4_the_same_fall_with_movement_at_eight_seconds_is_recovered_movement() {
        val engine = started()

        engine.play(humanFall(stillSeconds = 10.0, moveAtSeconds = 8.0))

        val verdict = rejections.first().verdict
        record(4, verdict)
        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, verdict.suppressionReason, verdict.explanation)
        assertTrue(falls.isEmpty())
        val elapsedNanos = verdict.decidedAtNanos - verdict.impactTimestampNanos
        assertTrue(
            elapsedNanos < EngineConfig().impactAnalysisWindowNanos + EngineConfig().immobilityWindowNanos,
            "the watch ran to completion instead of exiting early: ${elapsedNanos / 1_000_000} ms",
        )
    }

    @Test
    fun `vector 5 the same fall with no barometer channel is still a fall`() {
        val engine = started(profile = noBarometerDevice)

        engine.play(humanFall(withBarometer = false))

        val verdict = falls.single().verdict
        record(5, verdict)
        assertTrue(verdict.isFall, verdict.explanation)
        val f = verdict.features
        assertTrue(f.pressureDeltaHpa.isNaN(), "pressureDeltaHpa was ${f.pressureDeltaHpa}")
        assertTrue(f.altitudeDropM.isNaN(), "altitudeDropM was ${f.altitudeDropM}")
        assertTrue(f.pressureRateHpaPerS.isNaN(), "pressureRateHpaPerS was ${f.pressureRateHpaPerS}")
        assertTrue(verdict.explanation.contains("drop n/a"), verdict.explanation)
        assertTrue(
            f.fallConfidence >= EngineConfig().fallConfidenceThreshold,
            "conf ${f.fallConfidence} without a barometer",
        )
        assertTrue(
            degradations.any { !it.fatal && it.reason.contains("barometer") },
            "a missing barometer was not reported: ${degradations.map { it.reason }}",
        )
    }

    @Test
    fun vector_6_the_same_fall_at_fifty_hertz_loses_the_pulse_width_but_not_the_fall() {
        val engine = started()

        engine.play(humanFall(rateHz = 50))

        val verdict = falls.single().verdict
        record(6, verdict)
        assertTrue(verdict.isFall, verdict.explanation)
        assertEquals(-1L, verdict.features.impactPulseWidthNanos, "50 Hz cannot resolve a 58 ms pulse")
        assertTrue(verdict.explanation.contains("w=n/a"), verdict.explanation)
        assertTrue(
            degradations.any { !it.fatal && it.reason.contains("escalat") },
            "a stream that never got faster than 50 Hz was not reported: ${degradations.map { it.reason }}",
        )
    }

    @Test
    fun vector_7_sitting_down_hard_opens_neither_door() {
        val engine = started()

        engine.play(sittingDownHard())

        assertNoCandidate(7, "sit-down: tilt 25 °/s, impact 3.1 g")
        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(listOf(SamplingTier.VIGILANT), tiers, "a sit-down escalated the sensor stack")
    }

    @Test
    fun vector_7_the_reason_the_spec_names_for_it_is_never_produced_by_the_engine() {
        val engine = started()

        engine.play(sittingDownHard())

        assertTrue(
            rejections.none { it.verdict.suppressionReason == SuppressionReason.NO_FREEFALL },
            "the engine produced NO_FREEFALL: ${rejections.map { it.verdict.explanation }}",
        )
    }

    @Test
    fun vector_8_an_elevator_descent_produces_no_candidate() {
        val engine = started()

        engine.play(elevatorDescent())

        assertNoCandidate(8, "elevator: +0.5 hPa over 6 s, no impact")
        assertEquals(listOf(SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun vector_9_a_slump_with_no_free_fall_is_a_fall_on_frail() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(slump())

        val verdict = falls.single().verdict
        record(9, verdict)
        assertTrue(verdict.isFall, verdict.explanation)
        val f = verdict.features
        assertTrue(f.freefallMinG.isNaN(), "a slump reported weightlessness")
        assertEquals(-1L, f.freefallDurationNanos)
        assertEquals(1.9f, f.impactPeakG, 0.3f)
        assertTrue(f.postureChangeDeg > 60f, "postureChangeDeg ${f.postureChangeDeg}")
        assertTrue(f.immobilityRatio > 0.9f, "immobilityRatio ${f.immobilityRatio}")
    }

    @Test
    fun vector_10_a_fall_delivered_in_one_second_bursts_is_still_a_fall() {
        val engine = started()

        engine.play(humanFall(), delivery = Delivery.BATCHED)

        val verdict = falls.single().verdict
        record(10, verdict)
        assertTrue(verdict.isFall, verdict.explanation)
        assertVector3Features(verdict.features)
    }

    @Test
    fun vector_11_a_jittered_and_gapped_stream_is_still_a_fall() {
        val engine = started()

        engine.play(jitteredFallWithAGap())

        val verdict = falls.single().verdict
        record(11, verdict)
        assertTrue(verdict.isFall, verdict.explanation)
        assertVector3Features(verdict.features)
        assertTrue(
            degradations.none { it.reason.contains("stale", ignoreCase = true) },
            "a 200 ms gap was called a stalled stream: ${degradations.map { it.reason }}",
        )
    }

    @Test
    fun vector_12_an_impact_that_clips_every_axis_is_counted_and_does_not_crash() {
        val engine = started(profile = fastDevice)

        engine.play(saturatingDrop())

        val verdict = rejections.single().verdict
        record(12, verdict)
        val f = verdict.features
        assertTrue(f.saturatedSampleCount > 0, "nothing saturated: ${verdict.explanation}")
        assertTrue(f.impactPeakG.isFinite(), "impactPeakG was ${f.impactPeakG}")
        assertTrue(f.impactJerk.isFinite(), "impactJerk was ${f.impactJerk}")
        assertTrue(f.impactEnergy.isFinite(), "impactEnergy was ${f.impactEnergy}")
        assertFalse(verdict.isFall, verdict.explanation)
    }

    @ParameterizedTest
    @EnumSource(SensitivityProfile::class)
    fun `every sensitivity preset resolves the same fall`(profile: SensitivityProfile) {
        val engine = started(EngineConfig.forProfile(profile))

        engine.play(humanFall())

        val verdict = falls.singleOrNull()?.verdict
        record(3, "$profile -> ${verdict?.explanation ?: rejections.map { it.verdict.explanation }}")
        assertTrue(verdict != null, "$profile suppressed the canonical fall")
        assertEquals(profile, engine.config.sensitivityProfile)
    }

    @Test
    fun `every rejected candidate is announced with a reason and a full vector`() {
        val engine = started()

        engine.play(
            signal(rateHz = 200, accelNoiseG = 0.003f) {
                rest(seconds = 2.0)
                gait(seconds = 20.0, cadenceHz = 2.6, amplitudeG = 0.45f)
                rest(seconds = 2.0)
            },
        )

        assertTrue(rejections.isNotEmpty(), "the stream produced no rejections to inspect")
        for (rejection in rejections) {
            assertTrue(rejection.verdict.suppressionReason != null, rejection.verdict.explanation)
            assertFalse(rejection.verdict.isFall)
            assertTrue(rejection.verdict.explanation.contains("| imp "), rejection.verdict.explanation)
            assertTrue(rejection.atNanos > 0)
        }
    }

    private fun specVector2Drop() =
        signal(rateHz = 2_000, accelNoiseG = 0.002f) {
            rest(seconds = 4.0)
            freefall(millis = 450, minG = 0.05f)
            impact(
                peakG = 30f,
                pulseMillis = 2,
                reboundPeaks = 2,
                reboundDecay = 0.3f,
                ringingHz = 30.0,
                ringingAmplitudeG = 6f,
                tailMillis = 300,
            )
            tumble(seconds = 0.25, peakRateRadS = 20f)
            tilt(degrees = 90f, overMillis = 150)
            still(seconds = 18.0, respirationG = 0f)
        }

    private fun sittingDownHard() =
        signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 3.0)
            gait(seconds = 5.0, cadenceHz = 1.7, amplitudeG = 0.10f)
            tilt(degrees = 25f, overMillis = 1_000)
            impact(peakG = 3.1f, pulseMillis = 90, tailMillis = 200)
            still(seconds = 18.0, respirationG = 0.01f)
        }

    private fun elevatorDescent() =
        signal(rateHz = 100, accelNoiseG = 0.006f) {
            rest(seconds = 3.0)
            freefall(millis = 1_500, minG = 0.90f)
            pressureStep(hPa = 0.5f, overMillis = 6_000)
            impact(peakG = 1.1f, pulseMillis = 1_500, tailMillis = 500)
            rest(seconds = 6.0)
        }

    private fun slump() =
        signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 3.0)
            gait(seconds = 7.0, cadenceHz = 1.6, amplitudeG = 0.10f)
            tilt(degrees = 28f, overMillis = 400)
            impact(peakG = 1.9f, pulseMillis = 70, tailMillis = 100)
            tilt(degrees = 60f, overMillis = 400)
            descend(metres = 0.9f, overMillis = 700)
            still(seconds = 20.0, respirationG = 0.01f)
        }

    private fun jitteredFallWithAGap() =
        signal(rateHz = 200, accelNoiseG = 0.004f, jitterNanos = 3_000_000L) {
            rest(seconds = 3.0)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.12f)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            descend(metres = 1.1f, overMillis = 700)
            still(seconds = 4.0, respirationG = 0.01f)
            gap(millis = 200)
            still(seconds = 16.0, respirationG = 0.01f)
        }

    private fun saturatingDrop() =
        signal(rateHz = 2_000, accelNoiseG = 0f) {
            rest(seconds = 3.0)
            tilt(degrees = 54.7356f, overMillis = 3_000)
            tilt(degrees = 45f, overMillis = 2_500, axis = SignalBuilder.Axis.Z)
            rest(seconds = 2.0)
            freefall(millis = 400, minG = 0.05f)
            impact(peakG = 60f, pulseMillis = 3, saturateAtG = FULL_SCALE_G * SQRT_3, tailMillis = 300)
            still(seconds = 18.0, respirationG = 0f)
        }

    private val noBarometerDevice = DeviceSensorProfile(
        id = "no-baro",
        sensors = listOf(
            SensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 200f, 300, 0.03f),
            SensorSpec(SensorChannel.GYROSCOPE, 34.9f, 0.001f, 200f, 300, 0.008f),
        ),
    )

    private fun assertVector3Features(f: FeatureVector) {
        assertEquals(0.45f, f.freefallMinG, 0.08f)
        assertEquals(4.2f, f.impactPeakG, 0.3f)
        assertNear(58_000_000L, f.impactPulseWidthNanos, 20_000_000L, "pulse width")
        assertEquals(85f, f.postureChangeDeg, 10f)
        assertTrue(f.immobilityRatio > 0.9f, "immobility ${f.immobilityRatio}")
    }

    private fun assertNoCandidate(vector: Int, what: String) {
        record(vector, "$what -> no candidate")
        assertTrue(rejections.isEmpty(), "expected silence, got ${rejections.map { it.verdict.explanation }}")
        assertTrue(falls.isEmpty(), "expected silence, got a fall")
    }

    private fun record(vector: Int, verdict: FallVerdict) = record(label(vector), verdict)

    private fun record(vector: Int, line: String) = record(label(vector), line)

    private fun label(vector: Int) = String.format(Locale.ROOT, "VECTOR %2d", vector)

    private companion object {
        const val SQRT_3 = 1.7320508f
        const val FULL_SCALE_G = 16f
    }
}
