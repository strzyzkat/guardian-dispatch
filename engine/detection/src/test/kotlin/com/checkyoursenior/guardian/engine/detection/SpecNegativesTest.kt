package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpecNegativesTest : EngineTestSupport() {
    @Test
    fun a_phone_dropped_on_tile_dies_at_the_drop_veto_but_only_at_a_200_g_peak() {
        val engine = started(profile = fastDevice)

        engine.play(deviceDrop())

        val verdict = rejections.single().verdict
        record("TILE", verdict)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, verdict.suppressionReason, verdict.explanation)
        assertEquals(0.72f, verdict.features.dropConfidence, 0.03f, verdict.explanation)
        assertNoFall()
    }

    @Test
    fun a_phone_dropped_on_carpet_slips_past_the_veto_and_dies_at_the_threshold() {
        val engine = started(profile = fastDevice)

        engine.play(carpetDrop())

        val verdict = rejections.single().verdict
        record("CARPET", verdict)
        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason, verdict.explanation)
        assertNoFall()

        val config = EngineConfig()
        assertEquals(0.45f, verdict.features.dropConfidence, 0.05f, verdict.explanation)
        assertTrue(
            verdict.features.dropConfidence < SPEC_8_CARPET_VETO_FLOOR,
            "the carpet veto reached §8's band after all (${verdict.features.dropConfidence}); " +
                "that is good news and it retires CCR-006's second half — update this line deliberately",
        )

        assertTrue(
            verdict.features.fallConfidence < config.fallConfidenceThreshold,
            "carpet reached ${verdict.features.fallConfidence} against ${config.fallConfidenceThreshold}",
        )
        record(
            "CARPET",
            "margin to the fall threshold: ${config.fallConfidenceThreshold - verdict.features.fallConfidence}",
        )
    }

    @Test
    fun a_phone_sliding_off_a_table_never_falls_long_enough() {
        val engine = started(profile = fastDevice)

        engine.play(slideOffTable())

        rejections.forEach { record("SLIDE", it.verdict) }
        assertEquals(
            listOf(SuppressionReason.FREEFALL_TOO_SHORT, SuppressionReason.NO_IMPACT_IN_WINDOW),
            rejections.map { it.verdict.suppressionReason },
            rejections.joinToString("\n") { it.verdict.explanation },
        )
        assertNoFall()
    }

    @Test
    fun sitting_down_hard_opens_neither_door() {
        val engine = started()

        engine.play(sittingDownHard())

        assertNothingHappened("SIT")
        assertEquals(listOf(SamplingTier.VIGILANT), tiers, "a sit-down escalated the sensor stack")
    }

    @Test
    fun lying_down_on_a_bed_is_a_candidate_that_dies_on_the_impact_gate() {
        val engine = started()

        engine.play(lyingDownOnABed())

        rejections.forEach { record("BED", it.verdict) }
        assertEquals(
            listOf(SuppressionReason.IMPACT_TOO_WEAK, SuppressionReason.NO_IMPACT_IN_WINDOW),
            rejections.map { it.verdict.suppressionReason },
            rejections.joinToString("\n") { it.verdict.explanation },
        )
        val verdict = rejections.first().verdict
        assertTrue(
            verdict.features.impactPeakG < EngineConfig().impactMinPeakG,
            "peak ${verdict.features.impactPeakG} g",
        )
        assertNoFall()
    }

    @Test
    fun lying_down_on_a_bed_is_still_only_too_weak_on_the_frail_profile() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(lyingDownOnABed())

        rejections.forEach { record("BED/FRAIL", it.verdict) }
        val verdict = rejections.first().verdict
        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, verdict.suppressionReason, verdict.explanation)
        assertNoFall()
    }

    @Test
    fun a_walking_pace_leaves_the_free_fall_gate_alone_entirely() {
        val engine = started()

        engine.play(jogging(amplitudeG = 0.20f))

        assertNothingHappened("GAIT/0.20g")
        assertEquals(listOf(SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun the_free_fall_gate_is_an_amplitude_threshold_and_not_a_noise_one() {
        val engine = started()

        engine.play(jogging(amplitudeG = 0.28f))

        assertNothingHappened("GAIT/0.28g")
    }

    @Test
    fun a_jog_deep_enough_to_go_weightless_opens_the_door_on_every_stride() {
        val engine = started()

        engine.play(jogging(amplitudeG = 0.45f))

        val escalations = tiers.count { it == SamplingTier.ARMED }
        record("JOG/0.45g", "${rejections.size} candidates in 20 s, $escalations escalations")
        assertTrue(rejections.isNotEmpty(), "the 0.45 g jog opened no door; this test is about the case where it does")
        assertEquals(
            setOf(SuppressionReason.IMPACT_TOO_WEAK),
            rejections.map { it.verdict.suppressionReason }.toSet(),
            rejections.joinToString("\n") { it.verdict.explanation },
        )
        assertNoFall()
    }

    @Test
    fun a_hard_run_reaches_the_immobility_watch_and_that_is_what_stops_it() {
        val engine = started()

        engine.play(hardRun())

        val verdict = rejections.first().verdict
        record("RUN", verdict)
        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, verdict.suppressionReason, verdict.explanation)
        assertTrue(visitedStates.contains(EngineState.IMMOBILITY_WATCH), "the run never reached the watch")
        assertNoFall()
    }

    @Test
    fun descending_stairs_produces_no_candidate() {
        val engine = started()

        engine.play(descendingStairs())

        assertNothingHappened("STAIRS")
    }

    @Test
    fun an_elevator_descent_produces_no_candidate_which_is_not_what_the_table_says() {
        val engine = started()

        engine.play(elevatorDescent())

        assertNothingHappened("ELEVATOR")
    }

    @Test
    fun a_car_over_a_pothole_never_falls_long_enough() {
        val engine = started()

        engine.play(pothole(dipMillis = 50))

        val verdict = rejections.first().verdict
        record("POTHOLE", verdict)
        assertEquals(SuppressionReason.FREEFALL_TOO_SHORT, verdict.suppressionReason, verdict.explanation)
        assertNoFall()
    }

    @Test
    fun a_pothole_bad_enough_to_open_the_door_dies_on_the_vibration_that_follows() {
        val engine = started()

        engine.play(pothole(dipMillis = 140, vibrationG = 0.20f))

        val verdict = rejections.first().verdict
        record("POTHOLE/ROUGH", verdict)
        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, verdict.suppressionReason, verdict.explanation)
        assertNoFall()
        assertRoadVibrationIsNotWalking(verdict)
    }

    @Test
    fun a_smooth_road_is_inside_the_stillness_band_and_the_posture_gate_is_what_saves_it() {
        val engine = started()

        engine.play(pothole(dipMillis = 140, vibrationG = 0.08f))

        val verdict = rejections.first().verdict
        record("POTHOLE/SMOOTH", verdict)
        assertTrue(
            verdict.suppressionReason in setOf(
                SuppressionReason.NO_POSTURE_CHANGE,
                SuppressionReason.ALTITUDE_INCONSISTENT,
                SuppressionReason.LOW_CONFIDENCE,
            ),
            "a smooth-road pothole died at ${verdict.suppressionReason}: ${verdict.explanation}",
        )
        assertEquals(1f, verdict.features.immobilityRatio, 0.05f, "0.08 g was not read as still after all")
        assertNoFall()
        assertRoadVibrationIsNotWalking(verdict)
    }

    @Test
    fun a_phone_tossed_onto_a_sofa_clears_every_hard_gate_and_is_stopped_by_the_threshold() {
        val engine = started()

        engine.play(sofaToss())

        val verdict = rejections.single().verdict
        record("SOFA", verdict)
        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason, verdict.explanation)
        assertTrue(
            verdict.features.dropConfidence < EngineConfig().dropVetoThreshold,
            "the veto caught the sofa, so the threshold went untested: ${verdict.explanation}",
        )
        assertNoFall()
    }

    @Test
    fun a_door_slam_with_the_phone_in_a_pocket_opens_no_door() {
        val engine = started()

        engine.play(doorSlam())

        assertNothingHappened("SLAM")
        assertEquals(listOf(SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun a_fall_the_user_gets_up_from_within_eight_seconds_is_recovered_movement() {
        val engine = started()

        engine.play(humanFall(stillSeconds = 10.0, moveAtSeconds = 8.0))

        val verdict = rejections.first().verdict
        record("RECOVERED", verdict)
        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, verdict.suppressionReason, verdict.explanation)
        assertNoFall()
    }

    private fun carpetDrop() =
        signal(rateHz = 2_000, accelNoiseG = 0.002f) {
            rest(seconds = 4.0)
            freefall(millis = 420, minG = 0.05f)
            impact(peakG = 8f, pulseMillis = 15, tailMillis = 300)
            tilt(degrees = 90f, overMillis = 200)
            still(seconds = 18.0, respirationG = 0f)
        }

    private fun slideOffTable() =
        signal(rateHz = 2_000, accelNoiseG = 0.002f) {
            rest(seconds = 4.0)
            freefall(millis = 55, minG = 0.30f)
            impact(peakG = 6f, pulseMillis = 5, reboundPeaks = 1, reboundDecay = 0.3f, tailMillis = 300)
            tilt(degrees = 40f, overMillis = 200)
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

    private fun lyingDownOnABed() =
        signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 3.0)
            gait(seconds = 6.0, cadenceHz = 1.6, amplitudeG = 0.10f)
            tilt(degrees = 45f, overMillis = 500)
            impact(peakG = 1.4f, pulseMillis = 220, tailMillis = 400)
            tilt(degrees = 45f, overMillis = 600)
            still(seconds = 20.0, respirationG = 0.01f)
        }

    private fun jogging(amplitudeG: Float) =
        signal(rateHz = 200, accelNoiseG = CONTRACT_NOISE_G) {
            rest(seconds = 2.0)
            gait(seconds = 20.0, cadenceHz = 2.6, amplitudeG = amplitudeG)
            rest(seconds = 2.0)
        }

    private fun hardRun() =
        signal(rateHz = 200, accelNoiseG = CONTRACT_NOISE_G) {
            rest(seconds = 2.0)
            repeat(40) {
                freefall(millis = 120, minG = 0.10f)
                impact(peakG = 3.2f, pulseMillis = 30, tailMillis = 130)
            }
            rest(seconds = 2.0)
        }

    private fun descendingStairs() =
        signal(rateHz = 200, accelNoiseG = 0.006f) {
            rest(seconds = 2.0)
            repeat(5) {
                gait(seconds = 2.4, cadenceHz = 1.5, amplitudeG = 0.20f)
                pressureStep(hPa = 0.09f, overMillis = 600)
            }
            rest(seconds = 2.0)
        }

    private fun elevatorDescent() =
        signal(rateHz = 100, accelNoiseG = 0.006f) {
            rest(seconds = 3.0)
            freefall(millis = 1_500, minG = 0.90f)
            pressureStep(hPa = 0.5f, overMillis = 6_000)
            impact(peakG = 1.1f, pulseMillis = 1_500, tailMillis = 500)
            rest(seconds = 6.0)
        }

    private fun pothole(dipMillis: Long, vibrationG: Float = 0.08f) =
        signal(rateHz = 200, accelNoiseG = CONTRACT_NOISE_G) {
            rest(seconds = 2.0)
            gait(seconds = 6.0, cadenceHz = 5.0, amplitudeG = vibrationG)
            freefall(millis = dipMillis, minG = 0.30f)
            impact(peakG = 3.5f, pulseMillis = 25, tailMillis = 200)
            gait(seconds = 20.0, cadenceHz = 5.0, amplitudeG = vibrationG)
        }

    private fun sofaToss() =
        signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 4.0)
            freefall(millis = 260, minG = 0.30f)
            impact(peakG = 2.8f, pulseMillis = 80, tailMillis = 200)
            tilt(degrees = 48f, overMillis = 300)
            still(seconds = 20.0, respirationG = 0f)
        }

    private fun doorSlam() =
        signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 2.0)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.10f)
            impact(peakG = 6f, pulseMillis = 4, tailMillis = 200)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.10f)
        }

    private fun assertRoadVibrationIsNotWalking(verdict: com.checkyoursenior.contract.FallVerdict) {
        assertFalse(
            verdict.features.preFallGaitDetected,
            "road vibration read as gait again: CCR-007 has regressed (${verdict.explanation})",
        )
    }

    private fun assertNoFall() {
        assertTrue(falls.isEmpty(), "a §8 negative alarmed: ${falls.map { it.verdict.explanation }}")
    }

    private fun assertNothingHappened(label: String) {
        record(label, "no candidate")
        assertTrue(rejections.isEmpty(), "expected silence, got ${rejections.map { it.verdict.explanation }}")
        assertNoFall()
    }

    private companion object {
        const val CONTRACT_NOISE_G = 0.003f

        const val SPEC_8_CARPET_VETO_FLOOR = 0.65f
    }
}
