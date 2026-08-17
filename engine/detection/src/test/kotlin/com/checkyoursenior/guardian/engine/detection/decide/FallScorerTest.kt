package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ScoringProfile
import com.checkyoursenior.guardian.engine.detection.featureVector
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FallScorerTest {
    private val defaults = ScoringProfile()

    private fun score(
        features: FeatureVector,
        scoring: ScoringProfile = defaults,
        rateHz: Float = FULL_RATE_HZ,
    ): EvidenceScore = FallScorer.score(features, scoring, rateHz)

    private fun fullEvidence(): FeatureVector = featureVector(
        impactPeakG = 4.2f,
        impactPulseWidthNanos = ms(60.0),
        highFrequencyRatio = 0.05f,
        totalRotationDeg = 100f,
        rotationAxisWanderDeg = 15f,
        postureChangeDeg = 85f,
        altitudeDropM = 1.5f,
        preFallGaitDetected = true,
        immobilityRatio = 1.0f,
        respirationBandEnergy = 0.20f,
    )

    @Test
    fun a_candidate_with_every_fall_indicator_saturated_scores_one() {
        val result = score(fullEvidence())

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(1.0f, result.coverage, TOLERANCE)
    }

    @Test
    fun the_nine_default_fall_weights_sum_to_one_so_the_score_is_the_plain_weighted_sum() {
        val sum = defaults.wFallImpactBand + defaults.wFallBroadPulse + defaults.wFallLowFrequency +
            defaults.wFallCoherentRotation + defaults.wFallPosture + defaults.wFallAltitude +
            defaults.wFallGait + defaults.wFallImmobility + defaults.wFallRespiration

        assertEquals(1.0f, sum, TOLERANCE)
        assertEquals(1.0f, score(fullEvidence()).measuredWeight, TOLERANCE)
    }

    @Test
    fun the_impact_band_term_ramps_up_over_the_human_range_and_back_down_above_it() {
        val profile = ZERO_WEIGHTS.copy(wFallImpactBand = 1f)

        assertEquals(0.5f, score(featureVector(impactPeakG = 2.75f), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(impactPeakG = 5.0f), profile).value, TOLERANCE)
        assertEquals(0.5f, score(featureVector(impactPeakG = 18.5f), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(impactPeakG = 30f), profile).value, TOLERANCE)
    }

    @Test
    fun the_broad_pulse_term_ramps_from_the_rigid_bound_to_the_human_bound() {
        val profile = ZERO_WEIGHTS.copy(wFallBroadPulse = 1f)

        assertEquals(0.5f, score(featureVector(impactPulseWidthNanos = ms(28.5)), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(impactPulseWidthNanos = ms(4.0)), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(impactPulseWidthNanos = ms(58.0)), profile).value, TOLERANCE)
    }

    @Test
    fun the_low_frequency_term_is_the_inverse_of_the_high_frequency_ratio() {
        val profile = ZERO_WEIGHTS.copy(wFallLowFrequency = 1f)

        assertEquals(0.5f, score(featureVector(highFrequencyRatio = 0.30f), profile).value, TOLERANCE)
        assertEquals(1.0f, score(featureVector(highFrequencyRatio = 0.10f), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(highFrequencyRatio = 0.60f), profile).value, TOLERANCE)
    }

    @Test
    fun the_coherent_rotation_term_needs_rotation_and_penalises_a_wandering_axis() {
        val profile = ZERO_WEIGHTS.copy(wFallCoherentRotation = 1f)

        val half = featureVector(totalRotationDeg = 57.5f, rotationAxisWanderDeg = 55f)
        assertEquals(0.25f, score(half, profile).value, TOLERANCE)

        val coherent = featureVector(totalRotationDeg = 57.5f, rotationAxisWanderDeg = 10f)
        assertEquals(0.5f, score(coherent, profile).value, TOLERANCE)

        val chaotic = featureVector(totalRotationDeg = 120f, rotationAxisWanderDeg = 85f)
        assertEquals(0.0f, score(chaotic, profile).value, TOLERANCE)
    }

    @Test
    fun the_posture_altitude_immobility_and_respiration_terms_read_their_own_ramp_bounds() {
        val posture = ZERO_WEIGHTS.copy(wFallPosture = 1f)
        assertEquals(0.5f, score(featureVector(postureChangeDeg = 47.5f), posture).value, TOLERANCE)

        val altitude = ZERO_WEIGHTS.copy(wFallAltitude = 1f)
        assertEquals(0.5f, score(featureVector(altitudeDropM = 0.9f), altitude).value, TOLERANCE)

        val immobility = ZERO_WEIGHTS.copy(wFallImmobility = 1f)
        assertEquals(0.5f, score(featureVector(immobilityRatio = 0.775f), immobility).value, TOLERANCE)

        val respiration = ZERO_WEIGHTS.copy(wFallRespiration = 1f)
        assertEquals(0.5f, score(featureVector(respirationBandEnergy = 0.07f), respiration).value, TOLERANCE)
    }

    @Test
    fun the_gait_term_is_a_bare_indicator_with_no_ramp() {
        val profile = ZERO_WEIGHTS.copy(wFallGait = 1f)

        assertEquals(1.0f, score(featureVector(preFallGaitDetected = true), profile).value, TOLERANCE)
        assertEquals(0.0f, score(featureVector(preFallGaitDetected = false), profile).value, TOLERANCE)
    }

    @Test
    fun a_phone_with_no_barometer_drops_the_altitude_weight_from_the_denominator() {
        val noBarometer = fullEvidence().copy(altitudeDropM = Float.NaN)

        val result = score(noBarometer)

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(1f - defaults.wFallAltitude, result.measuredWeight, TOLERANCE)
        assertEquals(1f - defaults.wFallAltitude, result.coverage, TOLERANCE)
    }

    @Test
    fun a_measured_zero_keeps_its_weight_where_an_unmeasurable_value_does_not() {
        val measuredNoDescent = fullEvidence().copy(altitudeDropM = 0f)
        val neverMeasured = fullEvidence().copy(altitudeDropM = Float.NaN)

        val measured = score(measuredNoDescent)
        val missing = score(neverMeasured)

        assertEquals(1f - defaults.wFallAltitude, measured.value, TOLERANCE)
        assertEquals(1.0f, measured.coverage, TOLERANCE)
        assertEquals(1.0f, missing.value, TOLERANCE)
        assertTrue(measured.value < missing.value, "a measured zero must dilute and a missing term must not")
    }

    @Test
    fun a_ramp_that_evaluates_to_zero_below_its_lower_bound_is_still_a_measurement() {
        val shallow = fullEvidence().copy(altitudeDropM = 0.3f)

        val result = score(shallow)

        assertEquals(1f - defaults.wFallAltitude, result.value, TOLERANCE)
        assertEquals(1.0f, result.coverage, TOLERANCE)
    }

    @Test
    fun several_unmeasurable_terms_renormalise_together() {
        val degraded = fullEvidence().copy(
            altitudeDropM = Float.NaN,
            totalRotationDeg = Float.NaN,
            rotationAxisWanderDeg = Float.NaN,
        )

        val result = score(degraded)

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(
            1f - defaults.wFallAltitude - defaults.wFallCoherentRotation,
            result.measuredWeight,
            TOLERANCE,
        )
    }

    @Test
    fun half_a_rotation_term_is_unmeasurable_and_takes_the_whole_term_with_it() {
        val halfRotation = fullEvidence().copy(totalRotationDeg = Float.NaN)

        val result = score(halfRotation)

        assertEquals(1f - defaults.wFallCoherentRotation, result.measuredWeight, TOLERANCE)
    }

    @Test
    fun below_the_measurable_rate_the_pulse_sentinel_removes_the_broad_pulse_term() {
        val noPulseWidth = fullEvidence().copy(impactPulseWidthNanos = FeatureVectors.UNMEASURABLE_LONG)

        val result = score(noPulseWidth, rateHz = 100f)

        assertEquals(1.0f, result.value, TOLERANCE)
        assertEquals(1f - defaults.wFallBroadPulse, result.measuredWeight, TOLERANCE)
    }

    @Test
    fun between_150_and_200_hz_the_broad_pulse_term_keeps_half_its_weight() {
        val halfWeight = defaults.wFallBroadPulse * PulseWidthPolicy.REDUCED_SCALE

        val saturated = score(fullEvidence(), rateHz = 175f)
        assertEquals(1.0f, saturated.value, TOLERANCE)
        assertEquals(1f - halfWeight, saturated.measuredWeight, TOLERANCE)

        val rigid = score(fullEvidence().copy(impactPulseWidthNanos = ms(4.0)), rateHz = 175f)
        val expected = (1f - defaults.wFallBroadPulse) / (1f - halfWeight)
        assertEquals(expected, rigid.value, TOLERANCE)
    }

    @Test
    fun at_or_above_200_hz_the_broad_pulse_term_keeps_all_of_it() {
        val rigidAtFullRate = score(fullEvidence().copy(impactPulseWidthNanos = ms(4.0)), rateHz = 200f)

        assertEquals(1f - defaults.wFallBroadPulse, rigidAtFullRate.value, TOLERANCE)
        assertEquals(1.0f, rigidAtFullRate.measuredWeight, TOLERANCE)
    }

    @Test
    fun an_unknown_achieved_rate_is_treated_as_the_reduced_band_not_the_full_one() {
        val unknownRate = score(fullEvidence(), rateHz = Float.NaN)

        assertEquals(
            1f - defaults.wFallBroadPulse * PulseWidthPolicy.REDUCED_SCALE,
            unknownRate.measuredWeight,
            TOLERANCE,
        )
    }

    @Test
    fun a_slump_entry_loses_no_fall_evidence_at_all() {
        val slump = fullEvidence().copy(
            freefallMinG = Float.NaN,
            freefallDurationNanos = FeatureVectors.UNMEASURABLE_LONG,
            freefallDepthRatio = Float.NaN,
        )

        assertEquals(1.0f, score(slump).coverage, TOLERANCE)
    }

    @Test
    fun a_vector_in_which_nothing_was_measured_scores_only_the_gait_term() {
        val result = score(FeatureVectors.unmeasurable())

        assertEquals(0.0f, result.value, TOLERANCE)
        assertEquals(defaults.wFallGait, result.measuredWeight, TOLERANCE)
        assertEquals(defaults.wFallGait, result.coverage, TOLERANCE)
    }

    @Test
    fun with_no_measurable_term_at_all_the_score_is_NaN_and_not_a_confident_zero() {
        val nothing = FallScorer.score(FeatureVectors.unmeasurable(), ZERO_WEIGHTS, FULL_RATE_HZ)

        assertTrue(nothing.value.isNaN(), "an empty denominator scored ${nothing.value}")
        assertFalse(nothing.isMeasurable)
        assertEquals(0f, nothing.measuredWeight)
    }

    @Test
    fun the_worked_example_from_the_spec_clears_the_default_threshold() {
        val result = score(specFallExample())

        assertTrue(result.value > 0.62f, "the spec's own worked fall example scored ${result.value}")
        assertEquals(1.0f, result.coverage, TOLERANCE)
    }

    @Test
    fun a_rigid_drop_scores_far_below_the_default_threshold_on_fall_evidence() {
        val result = score(specDropExample())

        assertTrue(result.value < 0.62f, "a rigid drop scored ${result.value} as a fall")
    }
}
