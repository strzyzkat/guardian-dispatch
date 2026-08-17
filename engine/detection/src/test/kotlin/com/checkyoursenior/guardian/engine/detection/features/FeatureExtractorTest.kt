package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.FreefallEpisode
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityOutcome
import com.checkyoursenior.guardian.engine.detection.phase.ImpactAnalysis
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeatureExtractorTest {
    private val episode = FreefallEpisode(
        startNanos = 1_000L,
        endNanos = 2_000L,
        durationNanos = 311_000_000L,
        minG = 0.41f,
        depthRatio = 0.62f,
        rejection = null,
    )

    private val impact = ImpactAnalysis(
        peakG = 4.23f,
        peakNanos = 9_999L,
        delayNanos = 24_000_000L,
        pulseWidthNanos = 58_000_000L,
        jerk = 1_900f,
        saturatedSampleCount = 3,
        energy = 0.37f,
        reboundPeakCount = 1,
        highFrequencyRatio = 0.21f,
    )

    private val rotation = RotationAnalysis(
        peakAngularRateRadS = 7.4f,
        totalRotationDeg = 74.5f,
        axisWanderDeg = 21.5f,
    )

    private val altitude = AltitudeAnalysis(
        pressureDeltaHpa = 0.134f,
        altitudeDropM = 1.12f,
        pressureRateHpaPerS = 0.263f,
        transitionLagNanos = -344_000_000L,
    )

    private val gait = GaitAnalysis(
        detected = true,
        cadenceHz = 1.786f,
        correlation = 0.998f,
        amplitudeG = 0.276f,
    )

    private val immobility = ImmobilityAnalysis(
        outcome = ImmobilityOutcome.COMPLETE,
        immobilityRatio = 0.93f,
        postImpactActivityG = 0.0069f,
        respirationBandEnergy = 0.482f,
        elapsedNanos = 15_000_000_000L,
    )

    private fun extract(
        freefall: FreefallEpisode? = episode,
        impactAnalysis: ImpactAnalysis = impact,
        rotationAnalysis: RotationAnalysis = rotation,
        postureChangeDeg: Float = 81.5f,
        altitudeAnalysis: AltitudeAnalysis = altitude,
        gaitAnalysis: GaitAnalysis = gait,
        immobilityAnalysis: ImmobilityAnalysis? = immobility,
        preFallStepCount: Int = 17,
    ): FeatureVector = FeatureExtractor.extract(
        freefall = freefall,
        impact = impactAnalysis,
        rotation = rotationAnalysis,
        postureChangeDeg = postureChangeDeg,
        altitude = altitudeAnalysis,
        gait = gaitAnalysis,
        immobility = immobilityAnalysis,
        preFallStepCount = preFallStepCount,
    )

    @Test
    fun every_field_comes_from_the_analysis_that_owns_it() {
        val v = extract()

        assertEquals(0.41f, v.freefallMinG)
        assertEquals(311_000_000L, v.freefallDurationNanos)
        assertEquals(0.62f, v.freefallDepthRatio)

        assertEquals(4.23f, v.impactPeakG)
        assertEquals(24_000_000L, v.impactDelayNanos)
        assertEquals(58_000_000L, v.impactPulseWidthNanos)
        assertEquals(1_900f, v.impactJerk)
        assertEquals(3, v.saturatedSampleCount)
        assertEquals(0.37f, v.impactEnergy)
        assertEquals(1, v.reboundPeakCount)
        assertEquals(0.21f, v.highFrequencyRatio)

        assertEquals(7.4f, v.peakAngularRateRadS)
        assertEquals(21.5f, v.rotationAxisWanderDeg)
        assertEquals(74.5f, v.totalRotationDeg)

        assertEquals(81.5f, v.postureChangeDeg)

        assertEquals(0.134f, v.pressureDeltaHpa)
        assertEquals(1.12f, v.altitudeDropM)
        assertEquals(0.263f, v.pressureRateHpaPerS)

        assertTrue(v.preFallGaitDetected)
        assertEquals(17, v.preFallStepCount)
        assertEquals(0.0069f, v.postImpactActivityG)
        assertEquals(0.93f, v.immobilityRatio)
        assertEquals(0.482f, v.respirationBandEnergy)
    }

    @Test
    fun the_two_confidences_are_left_unset_for_the_verdict_builder() {
        val v = extract()

        assertTrue(v.fallConfidence.isNaN())
        assertTrue(v.dropConfidence.isNaN())
    }

    @Test
    fun a_slump_entry_reports_the_free_fall_features_absent_not_zero() {
        val v = extract(freefall = null)

        assertTrue(v.freefallMinG.isNaN())
        assertEquals(FeatureVectors.UNMEASURABLE_LONG, v.freefallDurationNanos)
        assertTrue(v.freefallDepthRatio.isNaN())
        assertEquals(4.23f, v.impactPeakG, "the rest of the vector must survive a slump entry")
    }

    @Test
    fun a_rejected_free_fall_still_reports_the_free_fall_it_measured() {
        val tooShort = episode.copy(durationNanos = 40_000_000L, rejection = SuppressionReason.FREEFALL_TOO_SHORT)

        val v = extract(freefall = tooShort, impactAnalysis = ImpactAnalysis.NONE, immobilityAnalysis = null)

        assertEquals(0.41f, v.freefallMinG)
        assertEquals(40_000_000L, v.freefallDurationNanos)
    }

    @Test
    fun an_impact_that_was_never_found_is_all_sentinels() {
        val v = extract(impactAnalysis = ImpactAnalysis.NONE)

        assertTrue(v.impactPeakG.isNaN())
        assertEquals(FeatureVectors.UNMEASURABLE_LONG, v.impactDelayNanos)
        assertEquals(FeatureVectors.UNMEASURABLE_LONG, v.impactPulseWidthNanos)
        assertTrue(v.impactJerk.isNaN())
        assertEquals(FeatureVectors.UNMEASURABLE_INT, v.saturatedSampleCount)
        assertTrue(v.impactEnergy.isNaN())
        assertEquals(FeatureVectors.UNMEASURABLE_INT, v.reboundPeakCount)
        assertTrue(v.highFrequencyRatio.isNaN())
    }

    @Test
    fun a_device_with_no_gyroscope_or_barometer_reports_those_five_unmeasurable() {
        val v = extract(
            rotationAnalysis = RotationAnalysis.UNMEASURABLE,
            altitudeAnalysis = AltitudeAnalysis.UNMEASURABLE,
        )

        assertTrue(v.peakAngularRateRadS.isNaN())
        assertTrue(v.rotationAxisWanderDeg.isNaN())
        assertTrue(v.totalRotationDeg.isNaN())
        assertTrue(v.pressureDeltaHpa.isNaN())
        assertTrue(v.altitudeDropM.isNaN())
        assertTrue(v.pressureRateHpaPerS.isNaN())
    }

    @Test
    fun an_immobility_window_that_never_ran_is_unmeasurable_not_perfectly_still() {
        val v = extract(immobilityAnalysis = null)

        assertTrue(v.immobilityRatio.isNaN())
        assertTrue(v.postImpactActivityG.isNaN())
        assertTrue(v.respirationBandEnergy.isNaN())
    }

    @Test
    fun an_unmeasurable_gait_window_reports_false_because_the_contract_has_nowhere_else_to_go() {
        val v = extract(gaitAnalysis = GaitAnalysis.UNMEASURABLE)

        assertTrue(!v.preFallGaitDetected)
    }

    @Test
    fun no_step_detector_reports_minus_one_steps() {
        val v = extract(preFallStepCount = FeatureVectors.UNMEASURABLE_INT)

        assertEquals(FeatureVectors.UNMEASURABLE_INT, v.preFallStepCount)
    }
}
