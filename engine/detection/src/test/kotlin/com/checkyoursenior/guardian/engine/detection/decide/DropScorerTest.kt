package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ScoringProfile
import com.checkyoursenior.guardian.engine.detection.featureVector
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DropScorerTest {
    private val defaults = ScoringProfile()

    private fun score(
        features: FeatureVector,
        scoring: ScoringProfile = defaults,
        rateHz: Float = FULL_RATE_HZ,
    ): EvidenceScore = DropScorer.score(features, scoring, rateHz)

    private fun fullEvidence(): FeatureVector = featureVector(
        freefallMinG = 0.02f,
        freefallDepthRatio = 1.0f,
        impactPulseWidthNanos = ms(3.0),
        saturatedSampleCount = 12,
        reboundPeakCount = 4,
        highFrequencyRatio = 0.70f,
        rotationAxisWanderDeg = 110f,
        peakAngularRateRadS = 20f,
        preFallGaitDetected = false,
        respirationBandEnergy = 0.0f,
    )

    @Test
    fun a_candidate_with_every_drop_indicator_saturated_scores_one() {
        val result = score(fullEvidence())

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(1.0f, result.coverage, TOLERANCE)
    }

    @Test
    fun the_nine_default_drop_weights_sum_to_one() {
        val sum = defaults.wDropWeightlessness + defaults.wDropDepthRatio + defaults.wDropThinPulse +
            defaults.wDropSaturation + defaults.wDropRebound + defaults.wDropHighFrequency +
            defaults.wDropChaoticTumble + defaults.wDropNoGait + defaults.wDropNoRespiration

        assertEquals(1.0f, sum, TOLERANCE)
    }

    @Test
    fun the_weightlessness_term_is_the_inverse_of_the_freefall_minimum() {
        val profile = ZERO_WEIGHTS.copy(wDropWeightlessness = 1f)

        assertEquals(0.5f, score(featureVector(freefallMinG = 0.225f), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(freefallMinG = 0.03f), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(freefallMinG = 0.55f), profile).value, TOLERANCE)
    }

    @Test
    fun the_depth_ratio_term_is_the_feature_itself_with_no_ramp() {
        val profile = ZERO_WEIGHTS.copy(wDropDepthRatio = 1f)

        assertEquals(0.37f, score(featureVector(freefallDepthRatio = 0.37f), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(freefallDepthRatio = 1.0f), profile).value, TOLERANCE)
    }

    @Test
    fun the_thin_pulse_term_ramps_down_over_its_own_bounds_not_the_fall_terms() {
        val profile = ZERO_WEIGHTS.copy(wDropThinPulse = 1f)

        assertEquals(0.5f, score(featureVector(impactPulseWidthNanos = ms(18.0)), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(impactPulseWidthNanos = ms(3.0)), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(impactPulseWidthNanos = ms(40.0)), profile).value, TOLERANCE)
    }

    @Test
    fun the_saturation_and_rebound_terms_ramp_over_counts() {
        val saturation = ZERO_WEIGHTS.copy(wDropSaturation = 1f)
        assertEquals(3f / 7f, score(featureVector(saturatedSampleCount = 4), saturation).value, TOLERANCE)
        assertEquals(0f, score(featureVector(saturatedSampleCount = 0), saturation).value, TOLERANCE)

        val rebound = ZERO_WEIGHTS.copy(wDropRebound = 1f)
        assertEquals(0.5f, score(featureVector(reboundPeakCount = 2), rebound).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(reboundPeakCount = 5), rebound).value, TOLERANCE)
    }

    @Test
    fun the_high_frequency_term_reads_the_drop_bounds_and_runs_the_opposite_way_to_the_fall_one() {
        val drop = ZERO_WEIGHTS.copy(wDropHighFrequency = 1f)
        val fall = ZERO_WEIGHTS.copy(wFallLowFrequency = 1f)
        val ringing = featureVector(highFrequencyRatio = 0.375f)

        assertEquals(0.5f, score(ringing, drop).value, TOLERANCE)
        assertEquals(0.25f, FallScorer.score(ringing, fall, FULL_RATE_HZ).value, TOLERANCE)
    }

    @Test
    fun the_chaotic_tumble_term_needs_both_a_wandering_axis_and_a_fast_one() {
        val profile = ZERO_WEIGHTS.copy(wDropChaoticTumble = 1f)

        val half = featureVector(rotationAxisWanderDeg = 65f, peakAngularRateRadS = 10f)
        assertEquals(0.25f, score(half, profile).value, TOLERANCE)

        val slowRoll = featureVector(rotationAxisWanderDeg = 95f, peakAngularRateRadS = 2f)
        assertEquals(0.0f, score(slowRoll, profile).value, TOLERANCE)
    }

    @Test
    fun the_no_gait_and_no_respiration_terms_are_inverted() {
        val noGait = ZERO_WEIGHTS.copy(wDropNoGait = 1f)
        assertEquals(1.0f, score(featureVector(preFallGaitDetected = false), noGait).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(preFallGaitDetected = true), noGait).value, TOLERANCE)

        val noRespiration = ZERO_WEIGHTS.copy(wDropNoRespiration = 1f)
        val breathing = featureVector(respirationBandEnergy = 0.045f)
        assertEquals(0.5f, score(breathing, noRespiration).value, TOLERANCE)
    }

    @Test
    fun a_slump_entry_removes_the_two_freefall_terms_and_28_percent_of_the_drop_weight() {
        val slump = fullEvidence().copy(
            freefallMinG = Float.NaN,
            freefallDurationNanos = FeatureVectors.UNMEASURABLE_LONG,
            freefallDepthRatio = Float.NaN,
        )

        val result = score(slump)

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(
            1f - defaults.wDropWeightlessness - defaults.wDropDepthRatio,
            result.measuredWeight,
            TOLERANCE,
        )
    }

    @Test
    fun a_phone_with_no_gyroscope_drops_only_the_tumble_term() {
        val noGyro = fullEvidence().copy(peakAngularRateRadS = Float.NaN, rotationAxisWanderDeg = Float.NaN)

        val result = score(noGyro)

        assertEquals(1f - defaults.wDropChaoticTumble, result.measuredWeight, TOLERANCE)
    }

    @Test
    fun count_sentinels_drop_their_terms_rather_than_reading_as_zero_counts() {
        val unknownCounts = fullEvidence().copy(
            saturatedSampleCount = FeatureVectors.UNMEASURABLE_INT,
            reboundPeakCount = FeatureVectors.UNMEASURABLE_INT,
        )

        val result = score(unknownCounts)

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(
            1f - defaults.wDropSaturation - defaults.wDropRebound,
            result.measuredWeight,
            TOLERANCE,
        )
    }

    @Test
    fun a_zero_count_keeps_its_weight_where_the_sentinel_does_not() {
        val measuredZero = fullEvidence().copy(saturatedSampleCount = 0)
        val neverMeasured = fullEvidence().copy(saturatedSampleCount = FeatureVectors.UNMEASURABLE_INT)

        assertEquals(1f - defaults.wDropSaturation, score(measuredZero).value, TOLERANCE)
        assertEquals(1.0f, score(neverMeasured).value, TOLERANCE)
    }

    @Test
    fun an_unmeasurable_respiration_band_drops_its_term_from_the_veto() {
        val lowRate = fullEvidence().copy(respirationBandEnergy = Float.NaN)

        assertEquals(1f - defaults.wDropNoRespiration, score(lowRate).measuredWeight, TOLERANCE)
    }

    @Test
    fun the_pulse_width_rate_bands_apply_to_the_thin_pulse_term_too() {
        val halfWeight = defaults.wDropThinPulse * PulseWidthPolicy.REDUCED_SCALE

        assertEquals(1f - halfWeight, score(fullEvidence(), rateHz = 175f).measuredWeight, TOLERANCE)
        assertEquals(1.0f, score(fullEvidence(), rateHz = 210f).measuredWeight, TOLERANCE)

        val noPulse = fullEvidence().copy(impactPulseWidthNanos = FeatureVectors.UNMEASURABLE_LONG)
        assertEquals(
            1f - defaults.wDropThinPulse,
            score(noPulse, rateHz = 100f).measuredWeight,
            TOLERANCE,
        )
    }

    @Test
    fun a_vector_in_which_nothing_was_measured_returns_a_full_veto_on_four_percent_coverage() {
        val result = score(FeatureVectors.unmeasurable())

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(defaults.wDropNoGait, result.coverage, TOLERANCE)
        assertTrue(result.coverage < 0.1f, "an all-sentinel veto claimed ${result.coverage} coverage")
    }

    @Test
    fun the_spec_worked_drop_example_clears_the_default_veto_threshold() {
        val result = score(specDropExample())

        assertTrue(result.value >= 0.70f, "the spec's own worked drop example scored ${result.value}")
    }

    @Test
    fun the_spec_worked_fall_example_is_nowhere_near_the_veto() {
        val result = score(specFallExample())

        assertTrue(result.value < 0.70f, "a human fall was vetoed as a drop at ${result.value}")
    }

    @Test
    fun a_dropped_phone_beats_a_human_fall_on_drop_evidence_and_loses_on_fall_evidence() {
        val fall = specFallExample()
        val drop = specDropExample()

        val fallEvidence = FallScorer.score(fall, defaults, FULL_RATE_HZ).value
        val dropOnFallEvidence = FallScorer.score(drop, defaults, FULL_RATE_HZ).value

        assertTrue(fallEvidence > dropOnFallEvidence, "$fallEvidence vs $dropOnFallEvidence")
        assertTrue(score(drop).value > score(fall).value)
    }
}
