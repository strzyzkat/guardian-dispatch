package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ScoringProfile
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors

object DropScorer {
    fun score(features: FeatureVector, scoring: ScoringProfile, achievedRateHz: Float): EvidenceScore {
        val evidence = WeightedEvidence()

        evidence.term(
            scoring.wDropWeightlessness,
            1f - MathX.ramp(features.freefallMinG, scoring.rampWeightlessLoG, scoring.rampWeightlessHiG),
        )
        evidence.term(scoring.wDropDepthRatio, MathX.clamp(features.freefallDepthRatio, 0f, 1f))
        evidence.term(
            scoring.wDropThinPulse,
            thinPulse(features, scoring),
            PulseWidthPolicy.weightScale(achievedRateHz),
        )
        evidence.term(scoring.wDropSaturation, saturation(features, scoring))
        evidence.term(scoring.wDropRebound, rebound(features, scoring))
        evidence.term(
            scoring.wDropHighFrequency,
            MathX.ramp(features.highFrequencyRatio, scoring.rampDropHighFreqLo, scoring.rampDropHighFreqHi),
        )
        evidence.term(scoring.wDropChaoticTumble, chaoticTumble(features, scoring))
        evidence.term(scoring.wDropNoGait, if (features.preFallGaitDetected) 0f else 1f)
        evidence.term(
            scoring.wDropNoRespiration,
            1f - MathX.ramp(features.respirationBandEnergy, scoring.rampNoRespirationLo, scoring.rampNoRespirationHi),
        )

        return evidence.score()
    }

    private fun thinPulse(features: FeatureVector, scoring: ScoringProfile): Float =
        if (FeatureVectors.isUnmeasurable(features.impactPulseWidthNanos)) {
            Float.NaN
        } else {
            1f - MathX.ramp(features.impactPulseWidthNanos, scoring.rampThinPulseLoNanos, scoring.rampThinPulseHiNanos)
        }

    private fun saturation(features: FeatureVector, scoring: ScoringProfile): Float =
        if (FeatureVectors.isUnmeasurable(features.saturatedSampleCount)) {
            Float.NaN
        } else {
            MathX.ramp(features.saturatedSampleCount, scoring.rampSaturationLo, scoring.rampSaturationHi)
        }

    private fun rebound(features: FeatureVector, scoring: ScoringProfile): Float =
        if (FeatureVectors.isUnmeasurable(features.reboundPeakCount)) {
            Float.NaN
        } else {
            MathX.ramp(features.reboundPeakCount, scoring.rampReboundLo, scoring.rampReboundHi)
        }

    private fun chaoticTumble(features: FeatureVector, scoring: ScoringProfile): Float {
        val wander =
            MathX.ramp(features.rotationAxisWanderDeg, scoring.rampChaoticWanderLoDeg, scoring.rampChaoticWanderHiDeg)
        val rate = MathX.ramp(features.peakAngularRateRadS, scoring.rampTumbleLoRadS, scoring.rampTumbleHiRadS)
        return wander * rate
    }
}
