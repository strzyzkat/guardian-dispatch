package com.checkyoursenior.guardian.model.incident

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SuppressionReason
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class UnresolvedIncident(
    val incidentId: String,
    val startedAtEpochMillis: Long,
    val impactEpochMillis: Long,
    val verdict: VerdictRecord,
)

@Serializable
data class VerdictRecord(
    val isFall: Boolean,
    val features: FeatureRecord,
    val suppressionReason: String?,
    val impactTimestampNanos: Long,
    val decidedAtNanos: Long,
    val explanation: String,
)

@Suppress("LongParameterList")
@Serializable
data class FeatureRecord(
    val freefallMinG: Float,
    val freefallDurationNanos: Long,
    val freefallDepthRatio: Float,
    val impactPeakG: Float,
    val impactDelayNanos: Long,
    val impactPulseWidthNanos: Long,
    val impactJerk: Float,
    val saturatedSampleCount: Int,
    val impactEnergy: Float,
    val reboundPeakCount: Int,
    val highFrequencyRatio: Float,
    val peakAngularRateRadS: Float,
    val rotationAxisWanderDeg: Float,
    val totalRotationDeg: Float,
    val postureChangeDeg: Float,
    val pressureDeltaHpa: Float,
    val altitudeDropM: Float,
    val pressureRateHpaPerS: Float,
    val preFallGaitDetected: Boolean,
    val preFallStepCount: Int,
    val postImpactActivityG: Float,
    val immobilityRatio: Float,
    val respirationBandEnergy: Float,
    val fallConfidence: Float,
    val dropConfidence: Float,
)

fun FallVerdict.toRecord(): VerdictRecord = VerdictRecord(
    isFall = isFall,
    features = features.toRecord(),
    suppressionReason = suppressionReason?.name,
    impactTimestampNanos = impactTimestampNanos,
    decidedAtNanos = decidedAtNanos,
    explanation = explanation,
)

fun VerdictRecord.toVerdict(): FallVerdict = FallVerdict(
    isFall = isFall,
    features = features.toFeatureVector(),
    suppressionReason = suppressionReason?.let { name ->
        SuppressionReason.entries.firstOrNull { it.name == name }
    },
    impactTimestampNanos = impactTimestampNanos,
    decidedAtNanos = decidedAtNanos,
    explanation = explanation,
)

private fun FeatureVector.toRecord(): FeatureRecord = FeatureRecord(
    freefallMinG = freefallMinG,
    freefallDurationNanos = freefallDurationNanos,
    freefallDepthRatio = freefallDepthRatio,
    impactPeakG = impactPeakG,
    impactDelayNanos = impactDelayNanos,
    impactPulseWidthNanos = impactPulseWidthNanos,
    impactJerk = impactJerk,
    saturatedSampleCount = saturatedSampleCount,
    impactEnergy = impactEnergy,
    reboundPeakCount = reboundPeakCount,
    highFrequencyRatio = highFrequencyRatio,
    peakAngularRateRadS = peakAngularRateRadS,
    rotationAxisWanderDeg = rotationAxisWanderDeg,
    totalRotationDeg = totalRotationDeg,
    postureChangeDeg = postureChangeDeg,
    pressureDeltaHpa = pressureDeltaHpa,
    altitudeDropM = altitudeDropM,
    pressureRateHpaPerS = pressureRateHpaPerS,
    preFallGaitDetected = preFallGaitDetected,
    preFallStepCount = preFallStepCount,
    postImpactActivityG = postImpactActivityG,
    immobilityRatio = immobilityRatio,
    respirationBandEnergy = respirationBandEnergy,
    fallConfidence = fallConfidence,
    dropConfidence = dropConfidence,
)

private fun FeatureRecord.toFeatureVector(): FeatureVector = FeatureVector(
    freefallMinG = freefallMinG,
    freefallDurationNanos = freefallDurationNanos,
    freefallDepthRatio = freefallDepthRatio,
    impactPeakG = impactPeakG,
    impactDelayNanos = impactDelayNanos,
    impactPulseWidthNanos = impactPulseWidthNanos,
    impactJerk = impactJerk,
    saturatedSampleCount = saturatedSampleCount,
    impactEnergy = impactEnergy,
    reboundPeakCount = reboundPeakCount,
    highFrequencyRatio = highFrequencyRatio,
    peakAngularRateRadS = peakAngularRateRadS,
    rotationAxisWanderDeg = rotationAxisWanderDeg,
    totalRotationDeg = totalRotationDeg,
    postureChangeDeg = postureChangeDeg,
    pressureDeltaHpa = pressureDeltaHpa,
    altitudeDropM = altitudeDropM,
    pressureRateHpaPerS = pressureRateHpaPerS,
    preFallGaitDetected = preFallGaitDetected,
    preFallStepCount = preFallStepCount,
    postImpactActivityG = postImpactActivityG,
    immobilityRatio = immobilityRatio,
    respirationBandEnergy = respirationBandEnergy,
    fallConfidence = fallConfidence,
    dropConfidence = dropConfidence,
)

private val JSON = Json {
    ignoreUnknownKeys = true
    allowSpecialFloatingPointValues = true
}

object UnresolvedIncidents {
    fun encode(incident: UnresolvedIncident): String =
        JSON.encodeToString(UnresolvedIncident.serializer(), incident)

    fun decode(encoded: String, onUnreadable: (Exception) -> Unit): UnresolvedIncident? = try {
        JSON.decodeFromString(UnresolvedIncident.serializer(), encoded)
    } catch (e: IllegalArgumentException) {
        onUnreadable(e)
        null
    }
}

object VerdictRecords {
    fun encode(verdict: VerdictRecord): String =
        JSON.encodeToString(VerdictRecord.serializer(), verdict)

    fun decode(encoded: String): VerdictRecord =
        JSON.decodeFromString(VerdictRecord.serializer(), encoded)
}
