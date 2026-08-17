package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeGate

data class CandidateEvidence(
    val features: FeatureVector,
    val impactTimestampNanos: Long,
    val decidedAtNanos: Long,
    val achievedRateHz: Float,
    val muted: Boolean,
    val entryRejection: SuppressionReason?,
    val sensorAccuracyReliable: Boolean,
    val altitudeGate: AltitudeGate,
)
