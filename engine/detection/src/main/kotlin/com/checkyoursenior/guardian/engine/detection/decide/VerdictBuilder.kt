package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeGate

class VerdictBuilder(private var config: EngineConfig) {
    fun reconfigure(config: EngineConfig) {
        this.config = config
    }

    fun build(evidence: CandidateEvidence): FallVerdict {
        val gateFailure = firstFailedGate(evidence)
        return if (gateFailure == null) {
            scoreAndDecide(evidence)
        } else {
            verdict(evidence, evidence.features, gateFailure)
        }
    }

    private fun firstFailedGate(evidence: CandidateEvidence): SuppressionReason? {
        val features = evidence.features
        return when {
            evidence.muted -> SuppressionReason.ENGINE_MUTED
            evidence.entryRejection != null -> evidence.entryRejection
            evidence.impactTimestampNanos < 0L -> SuppressionReason.NO_IMPACT_IN_WINDOW
            !atLeast(features.impactPeakG, config.impactMinPeakG) -> SuppressionReason.IMPACT_TOO_WEAK
            !evidence.sensorAccuracyReliable -> SuppressionReason.SENSOR_UNRELIABLE
            !atLeast(features.immobilityRatio, config.immobilityRequiredRatio) ->
                SuppressionReason.RECOVERED_MOVEMENT
            !corroborated(evidence) -> corroborationFailure(evidence)
            else -> null
        }
    }

    private fun corroborated(evidence: CandidateEvidence): Boolean =
        atLeast(evidence.features.postureChangeDeg, config.minPostureChangeDeg) ||
            evidence.altitudeGate == AltitudeGate.PASSED

    private fun corroborationFailure(evidence: CandidateEvidence): SuppressionReason =
        if (evidence.altitudeGate == AltitudeGate.FAILED) {
            SuppressionReason.ALTITUDE_INCONSISTENT
        } else {
            SuppressionReason.NO_POSTURE_CHANGE
        }

    private fun scoreAndDecide(evidence: CandidateEvidence): FallVerdict {
        val scoring = config.scoring
        val fall = FallScorer.score(evidence.features, scoring, evidence.achievedRateHz)
        val drop = DropScorer.score(evidence.features, scoring, evidence.achievedRateHz)
        val scored = evidence.features.copy(fallConfidence = fall.value, dropConfidence = drop.value)

        val reason = when {
            vetoes(drop) -> SuppressionReason.CLASSIFIED_AS_DEVICE_DROP
            !confident(fall) -> SuppressionReason.LOW_CONFIDENCE
            else -> null
        }
        return verdict(evidence, scored, reason)
    }

    private fun vetoes(drop: EvidenceScore): Boolean =
        drop.isMeasurable && drop.value >= config.dropVetoThreshold

    private fun confident(fall: EvidenceScore): Boolean =
        fall.isMeasurable && fall.value >= config.fallConfidenceThreshold

    private fun verdict(
        evidence: CandidateEvidence,
        features: FeatureVector,
        reason: SuppressionReason?,
    ): FallVerdict {
        val isFall = reason == null
        return FallVerdict(
            isFall = isFall,
            features = features,
            suppressionReason = reason,
            impactTimestampNanos = evidence.impactTimestampNanos,
            decidedAtNanos = evidence.decidedAtNanos,
            explanation = VerdictExplanation.render(tag(isFall, reason), features, evidence.achievedRateHz),
        )
    }

    private fun tag(isFall: Boolean, reason: SuppressionReason?): String = when {
        isFall -> "FALL"
        reason == SuppressionReason.CLASSIFIED_AS_DEVICE_DROP -> "DROP"
        else -> reason?.name.orEmpty()
    }

    private fun atLeast(value: Float, threshold: Float): Boolean = !value.isNaN() && value >= threshold
}
