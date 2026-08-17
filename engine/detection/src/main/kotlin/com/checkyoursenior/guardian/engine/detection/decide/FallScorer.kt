package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ScoringProfile
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors

object FallScorer {
    fun score(features: FeatureVector, scoring: ScoringProfile, achievedRateHz: Float): EvidenceScore {
        val evidence = WeightedEvidence()

        evidence.term(scoring.wFallImpactBand, impactBand(features, scoring))
        evidence.term(
            scoring.wFallBroadPulse,
            broadPulse(features, scoring),
            PulseWidthPolicy.weightScale(achievedRateHz),
        )
        evidence.term(
            scoring.wFallLowFrequency,
            1f - MathX.ramp(features.highFrequencyRatio, scoring.rampHighFreqLo, scoring.rampHighFreqHi),
        )
        evidence.term(scoring.wFallCoherentRotation, coherentRotation(features, scoring))
        evidence.term(
            scoring.wFallPosture,
            MathX.ramp(features.postureChangeDeg, scoring.rampPostureLoDeg, scoring.rampPostureHiDeg),
        )
        evidence.term(
            scoring.wFallAltitude,
            MathX.ramp(features.altitudeDropM, scoring.rampAltitudeLoM, scoring.rampAltitudeHiM),
        )
        evidence.term(scoring.wFallGait, if (features.preFallGaitDetected) 1f else 0f)
        evidence.term(
            scoring.wFallImmobility,
            MathX.ramp(features.immobilityRatio, scoring.rampImmobilityLo, scoring.rampImmobilityHi),
        )
        evidence.term(
            scoring.wFallRespiration,
            MathX.ramp(features.respirationBandEnergy, scoring.rampRespirationLo, scoring.rampRespirationHi),
        )

        return evidence.score()
    }

    private fun impactBand(features: FeatureVector, scoring: ScoringProfile): Float {
        val inBand = MathX.ramp(features.impactPeakG, scoring.rampImpactPeakLoG, scoring.rampImpactPeakHiG)
        val excessive =
            MathX.ramp(features.impactPeakG, scoring.rampImpactExcessiveLoG, scoring.rampImpactExcessiveHiG)
        return inBand * (1f - excessive)
    }

    private fun broadPulse(features: FeatureVector, scoring: ScoringProfile): Float =
        if (FeatureVectors.isUnmeasurable(features.impactPulseWidthNanos)) {
            Float.NaN
        } else {
            MathX.ramp(features.impactPulseWidthNanos, scoring.rigidPulseNanos, scoring.humanPulseNanos)
        }

    private fun coherentRotation(features: FeatureVector, scoring: ScoringProfile): Float {
        val rotation = MathX.ramp(features.totalRotationDeg, scoring.rampRotationLoDeg, scoring.rampRotationHiDeg)
        val wander =
            MathX.ramp(features.rotationAxisWanderDeg, scoring.rampAxisWanderLoDeg, scoring.rampAxisWanderHiDeg)
        return rotation * (1f - wander)
    }
}
