package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.engine.detection.featureVector
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeGate
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VerdictBuilderTest {
    private val config = EngineConfig()
    private val builder = VerdictBuilder(config)

    private val impactNanos = 5_000_000_000L
    private val decidedNanos = 21_000_000_000L

    private fun evidence(
        features: FeatureVector = specFallExample(),
        muted: Boolean = false,
        entryRejection: SuppressionReason? = null,
        impactTimestampNanos: Long = impactNanos,
        sensorAccuracyReliable: Boolean = true,
        altitudeGate: AltitudeGate = AltitudeGate.NOT_EVALUATED,
        achievedRateHz: Float = FULL_RATE_HZ,
    ) = CandidateEvidence(
        features = features,
        impactTimestampNanos = impactTimestampNanos,
        decidedAtNanos = decidedNanos,
        achievedRateHz = achievedRateHz,
        muted = muted,
        entryRejection = entryRejection,
        sensorAccuracyReliable = sensorAccuracyReliable,
        altitudeGate = altitudeGate,
    )

    private fun reasonFor(evidence: CandidateEvidence) = builder.build(evidence).suppressionReason

    @Test
    fun the_spec_fall_example_clears_every_gate_the_veto_and_the_threshold() {
        val verdict = builder.build(evidence())

        assertTrue(verdict.isFall)
        assertNull(verdict.suppressionReason)
        assertEquals(impactNanos, verdict.impactTimestampNanos)
        assertEquals(decidedNanos, verdict.decidedAtNanos)
    }

    @Test
    fun a_confirmed_fall_carries_both_confidences_in_its_feature_vector() {
        val verdict = builder.build(evidence())

        assertEquals(0.918f, verdict.features.fallConfidence, 1e-3f)
        assertEquals(0.0057f, verdict.features.dropConfidence, 1e-3f)
    }

    private fun sofaToss(): FeatureVector = featureVector(
        freefallMinG = 0.5f,
        freefallDurationNanos = 120_000_000L,
        freefallDepthRatio = 0.0f,
        impactPeakG = 2.8f,
        impactPulseWidthNanos = 60_000_000L,
        impactJerk = 8.0e2f,
        saturatedSampleCount = 0,
        reboundPeakCount = 0,
        highFrequencyRatio = 0.10f,
        peakAngularRateRadS = 2.0f,
        totalRotationDeg = 10f,
        rotationAxisWanderDeg = 15f,
        postureChangeDeg = 45f,
        altitudeDropM = 0.2f,
        preFallGaitDetected = false,
        immobilityRatio = 0.95f,
        respirationBandEnergy = 0.0f,
    )

    @Test
    fun a_phone_tossed_onto_a_sofa_clears_every_hard_gate_and_is_stopped_by_the_threshold() {
        val verdict = builder.build(evidence(features = sofaToss()))

        assertFalse(verdict.isFall)
        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason)
        assertTrue(
            verdict.features.dropConfidence < config.dropVetoThreshold,
            "the sofa is not a rigid floor: the veto must not be what saves us here",
        )
    }

    @Test
    fun g0_a_muted_engine_is_rejected_before_any_feature_is_read() {
        val verdict = builder.build(evidence(muted = true))

        assertFalse(verdict.isFall)
        assertEquals(SuppressionReason.ENGINE_MUTED, verdict.suppressionReason)
    }

    @Test
    fun g1_the_entry_rejection_becomes_the_verdict_reason_unchanged() {
        val entryReasons = listOf(
            SuppressionReason.NO_FREEFALL,
            SuppressionReason.FREEFALL_TOO_SHORT,
            SuppressionReason.FREEFALL_TOO_LONG,
        )

        for (reason in entryReasons) {
            assertEquals(reason, reasonFor(evidence(entryRejection = reason)))
        }
    }

    @Test
    fun g0_beats_g1_so_a_muted_engine_never_reports_a_freefall_problem() {
        val reason = reasonFor(evidence(muted = true, entryRejection = SuppressionReason.FREEFALL_TOO_LONG))

        assertEquals(SuppressionReason.ENGINE_MUTED, reason)
    }

    @Test
    fun g2_no_impact_timestamp_means_no_peak_was_found_at_all() {
        val reason = reasonFor(
            evidence(features = specFallExample().copy(impactPeakG = Float.NaN), impactTimestampNanos = -1L),
        )

        assertEquals(SuppressionReason.NO_IMPACT_IN_WINDOW, reason)
    }

    @Test
    fun g2_beats_g3_so_an_empty_window_is_never_reported_as_a_weak_impact() {
        val reason = reasonFor(
            evidence(features = specFallExample().copy(impactPeakG = 0.1f), impactTimestampNanos = -1L),
        )

        assertEquals(SuppressionReason.NO_IMPACT_IN_WINDOW, reason)
    }

    @Test
    fun g3_a_peak_below_the_configured_minimum_is_too_weak() {
        val reason = reasonFor(evidence(features = specFallExample().copy(impactPeakG = 2.59f)))

        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, reason)
    }

    @Test
    fun g3_a_peak_exactly_at_the_configured_minimum_passes_because_the_gate_is_inclusive() {
        val verdict = builder.build(
            evidence(features = specFallExample().copy(impactPeakG = config.impactMinPeakG)),
        )

        assertTrue(verdict.isFall)
    }

    @Test
    fun g3_an_unmeasured_peak_is_too_weak_rather_than_strong_enough() {
        val reason = reasonFor(evidence(features = specFallExample().copy(impactPeakG = Float.NaN)))

        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, reason)
    }

    @Test
    fun g4_an_unreliable_sensor_stack_suppresses_the_candidate() {
        val reason = reasonFor(evidence(sensorAccuracyReliable = false))

        assertEquals(SuppressionReason.SENSOR_UNRELIABLE, reason)
    }

    @Test
    fun g3_beats_g4_so_the_impact_gate_is_reported_before_the_sensor_stack() {
        val reason = reasonFor(
            evidence(
                features = specFallExample().copy(impactPeakG = 1.0f),
                sensorAccuracyReliable = false,
            ),
        )

        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, reason)
    }

    @Test
    fun g5_a_stillness_ratio_below_the_requirement_is_recovered_movement() {
        val reason = reasonFor(evidence(features = specFallExample().copy(immobilityRatio = 0.79f)))

        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, reason)
    }

    @Test
    fun g5_a_stillness_ratio_exactly_at_the_requirement_passes() {
        val verdict = builder.build(
            evidence(features = specFallExample().copy(immobilityRatio = config.immobilityRequiredRatio)),
        )

        assertTrue(verdict.isFall)
    }

    @Test
    fun g5_an_unmeasured_stillness_ratio_suppresses_rather_than_confirms() {
        val reason = reasonFor(evidence(features = specFallExample().copy(immobilityRatio = Float.NaN)))

        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, reason)
    }

    @Test
    fun g4_beats_g5_so_an_unreliable_stack_is_reported_before_the_movement() {
        val reason = reasonFor(
            evidence(
                features = specFallExample().copy(immobilityRatio = 0.1f),
                sensorAccuracyReliable = false,
            ),
        )

        assertEquals(SuppressionReason.SENSOR_UNRELIABLE, reason)
    }

    @Test
    fun g6_posture_alone_corroborates_on_a_phone_with_no_barometer() {
        val verdict = builder.build(evidence(altitudeGate = AltitudeGate.NOT_EVALUATED))

        assertTrue(verdict.isFall, "an 81° posture change must not need a barometer to be believed")
    }

    @Test
    fun g6_altitude_alone_corroborates_when_the_orientation_barely_moved() {
        val verdict = builder.build(
            evidence(
                features = specFallExample().copy(postureChangeDeg = 5f),
                altitudeGate = AltitudeGate.PASSED,
            ),
        )

        assertTrue(verdict.isFall, "a phone in a bag can fall a metre without rotating")
    }

    @Test
    fun g6_a_barometer_that_contradicts_the_fall_reports_altitude_inconsistent() {
        val reason = reasonFor(
            evidence(
                features = specFallExample().copy(postureChangeDeg = 5f),
                altitudeGate = AltitudeGate.FAILED,
            ),
        )

        assertEquals(SuppressionReason.ALTITUDE_INCONSISTENT, reason)
    }

    @Test
    fun g6_with_no_barometer_and_no_posture_change_reports_no_posture_change() {
        val reason = reasonFor(
            evidence(
                features = specFallExample().copy(postureChangeDeg = 5f),
                altitudeGate = AltitudeGate.NOT_EVALUATED,
            ),
        )

        assertEquals(SuppressionReason.NO_POSTURE_CHANGE, reason)
    }

    @Test
    fun g6_an_unmeasured_posture_falls_back_to_the_barometer_rather_than_passing() {
        val corroborated = builder.build(
            evidence(
                features = specFallExample().copy(postureChangeDeg = Float.NaN),
                altitudeGate = AltitudeGate.PASSED,
            ),
        )
        val alone = reasonFor(
            evidence(
                features = specFallExample().copy(postureChangeDeg = Float.NaN),
                altitudeGate = AltitudeGate.NOT_EVALUATED,
            ),
        )

        assertTrue(corroborated.isFall)
        assertEquals(SuppressionReason.NO_POSTURE_CHANGE, alone)
    }

    @Test
    fun g6_the_posture_gate_is_inclusive_at_the_configured_minimum() {
        val atGate = builder.build(
            evidence(features = specFallExample().copy(postureChangeDeg = config.minPostureChangeDeg)),
        )
        val justUnder = reasonFor(
            evidence(features = specFallExample().copy(postureChangeDeg = config.minPostureChangeDeg - 0.01f)),
        )

        assertTrue(atGate.isFall)
        assertEquals(SuppressionReason.NO_POSTURE_CHANGE, justUnder)
    }

    @Test
    fun g5_beats_g6_so_a_user_who_got_up_is_never_reported_as_a_barometer_problem() {
        val reason = reasonFor(
            evidence(
                features = specFallExample().copy(immobilityRatio = 0.1f, postureChangeDeg = 5f),
                altitudeGate = AltitudeGate.FAILED,
            ),
        )

        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, reason)
    }

    @Test
    fun the_spec_drop_example_is_vetoed_as_a_device_drop() {
        val verdict = builder.build(evidence(features = specDropExample()))

        assertFalse(verdict.isFall)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, verdict.suppressionReason)
    }

    @Test
    fun the_drop_veto_runs_before_the_fall_threshold_and_wins() {
        val bothHigh = specFallExample().copy(
            freefallMinG = 0.05f,
            freefallDepthRatio = 1.0f,
            impactPulseWidthNanos = 3_000_000L,
            saturatedSampleCount = 9,
            reboundPeakCount = 3,
            highFrequencyRatio = 0.60f,
        )

        val verdict = builder.build(evidence(features = bothHigh))

        assertTrue(verdict.features.dropConfidence >= config.dropVetoThreshold)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, verdict.suppressionReason)
    }

    @Test
    fun a_drop_score_exactly_at_the_veto_threshold_vetoes_because_the_comparison_is_inclusive() {
        val tuned = config.copy(dropVetoThreshold = dropConfidenceOf(specDropExample()))
        val verdict = VerdictBuilder(tuned).build(evidence(features = specDropExample()))

        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, verdict.suppressionReason)
    }

    @Test
    fun a_fall_score_below_the_profile_threshold_is_low_confidence() {
        val tuned = config.copy(fallConfidenceThreshold = 0.95f)
        val verdict = VerdictBuilder(tuned).build(evidence())

        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason)
    }

    @Test
    fun a_fall_score_exactly_at_the_threshold_is_a_fall_because_only_below_is_rejected() {
        val tuned = config.copy(fallConfidenceThreshold = fallConfidenceOf(specFallExample()))
        val verdict = VerdictBuilder(tuned).build(evidence())

        assertTrue(verdict.isFall)
    }

    @Test
    fun an_unmeasurable_fall_score_is_low_confidence_and_never_a_fall() {
        val noFallWeights = config.copy(
            scoring = ZERO_WEIGHTS.copy(wDropThinPulse = 1f),
            dropVetoThreshold = 2f,
        )
        val verdict = VerdictBuilder(noFallWeights).build(evidence())

        assertTrue(verdict.features.fallConfidence.isNaN())
        assertFalse(verdict.isFall)
        assertEquals(SuppressionReason.LOW_CONFIDENCE, verdict.suppressionReason)
    }

    @Test
    fun an_unmeasurable_drop_score_cannot_veto() {
        val noDropWeights = config.copy(scoring = ZERO_WEIGHTS.copy(wFallPosture = 1f))
        val verdict = VerdictBuilder(noDropWeights).build(evidence())

        assertTrue(verdict.features.dropConfidence.isNaN())
        assertTrue(verdict.isFall)
    }

    @Test
    fun an_all_sentinel_candidate_is_stopped_by_the_impact_gate_long_before_the_veto() {
        val verdict = builder.build(evidence(features = featureVector(), impactTimestampNanos = -1L))

        assertEquals(SuppressionReason.NO_IMPACT_IN_WINDOW, verdict.suppressionReason)
        assertTrue(verdict.features.dropConfidence.isNaN(), "a gate rejection must not invent a score")
    }

    @Test
    fun a_gate_rejection_leaves_both_confidences_unmeasured_rather_than_scoring_a_hollow_vector() {
        val verdict = builder.build(evidence(muted = true))

        assertTrue(verdict.features.fallConfidence.isNaN())
        assertTrue(verdict.features.dropConfidence.isNaN())
    }

    @Test
    fun a_rejection_still_carries_the_whole_feature_vector_and_both_timestamps() {
        val verdict = builder.build(evidence(sensorAccuracyReliable = false))

        assertEquals(4.2f, verdict.features.impactPeakG, TOLERANCE)
        assertEquals(impactNanos, verdict.impactTimestampNanos)
        assertEquals(decidedNanos, verdict.decidedAtNanos)
    }

    @Test
    fun the_explanation_leads_with_fall_for_a_confirmed_fall_and_drop_for_a_veto() {
        assertTrue(builder.build(evidence()).explanation.startsWith("FALL  conf="))
        assertTrue(
            builder.build(evidence(features = specDropExample())).explanation.startsWith("DROP  conf="),
        )
    }

    @Test
    fun the_explanation_of_any_other_rejection_leads_with_the_suppression_reason() {
        val explanation = builder.build(evidence(sensorAccuracyReliable = false)).explanation

        assertTrue(explanation.startsWith("SENSOR_UNRELIABLE conf="), explanation)
    }

    @Test
    fun every_suppression_reason_in_the_contract_is_reachable_from_this_builder() {
        val produced = casesPerReason().map { reasonFor(it) }.toSet()

        assertEquals(SuppressionReason.entries.toSet(), produced)
    }

    private fun casesPerReason(): List<CandidateEvidence> = listOf(
        evidence(muted = true),
        evidence(entryRejection = SuppressionReason.NO_FREEFALL),
        evidence(entryRejection = SuppressionReason.FREEFALL_TOO_SHORT),
        evidence(entryRejection = SuppressionReason.FREEFALL_TOO_LONG),
        evidence(impactTimestampNanos = -1L),
        evidence(features = specFallExample().copy(impactPeakG = 1.0f)),
        evidence(sensorAccuracyReliable = false),
        evidence(features = specFallExample().copy(immobilityRatio = 0.1f)),
        evidence(features = specFallExample().copy(postureChangeDeg = 5f), altitudeGate = AltitudeGate.FAILED),
        evidence(features = specFallExample().copy(postureChangeDeg = 5f)),
        evidence(features = specDropExample()),
        evidence(features = sofaToss()),
    )

    @Test
    fun reconfigure_moves_the_thresholds_without_rebuilding_the_engine() {
        val subject = VerdictBuilder(config)
        assertTrue(subject.build(evidence()).isFall)

        subject.reconfigure(config.copy(fallConfidenceThreshold = 0.99f))

        assertEquals(SuppressionReason.LOW_CONFIDENCE, subject.build(evidence()).suppressionReason)
    }

    @Test
    fun the_frail_profile_believes_a_soft_impact_the_balanced_profile_calls_too_weak() {
        val soft = specFallExample().copy(impactPeakG = 2.0f)

        val balanced = reasonFor(evidence(features = soft))
        val frail = VerdictBuilder(EngineConfig.forProfile(SensitivityProfile.FRAIL))
            .build(evidence(features = soft))

        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, balanced)
        assertTrue(frail.isFall, "FRAIL exists for exactly this candidate: impactMinPeakG 1.8 g")
    }

    private fun fallConfidenceOf(features: FeatureVector) =
        FallScorer.score(features, config.scoring, FULL_RATE_HZ).value

    private fun dropConfidenceOf(features: FeatureVector) =
        DropScorer.score(features, config.scoring, FULL_RATE_HZ).value
}
