package com.checkyoursenior.contract

enum class EngineState {

    IDLE,

    MONITORING,

    FREEFALL_CANDIDATE,

    IMPACT_ANALYSIS,

    IMMOBILITY_WATCH,

    FALL_CONFIRMED,

    COOLDOWN,
}

enum class SuppressionReason {
    NO_FREEFALL,
    FREEFALL_TOO_SHORT,
    FREEFALL_TOO_LONG,

    NO_IMPACT_IN_WINDOW,

    IMPACT_TOO_WEAK,

    CLASSIFIED_AS_DEVICE_DROP,

    RECOVERED_MOVEMENT,

    ALTITUDE_INCONSISTENT,

    NO_POSTURE_CHANGE,

    LOW_CONFIDENCE,

    SENSOR_UNRELIABLE,

    ENGINE_MUTED,
}

data class FeatureVector(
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
) {
    companion object {

        const val FIELD_COUNT: Int = 25
    }
}

data class FallVerdict(
    val isFall: Boolean,
    val features: FeatureVector,
    val suppressionReason: SuppressionReason?,
    val impactTimestampNanos: Long,
    val decidedAtNanos: Long,
    val explanation: String,
)

sealed interface EngineEvent {
    val atNanos: Long

    data class StateChanged(
        override val atNanos: Long,
        val from: EngineState,
        val to: EngineState,
    ) : EngineEvent

    data class TierRequested(
        override val atNanos: Long,
        val tier: SamplingTier,
    ) : EngineEvent

    data class CandidateRejected(
        override val atNanos: Long,
        val verdict: FallVerdict,
    ) : EngineEvent

    data class FallDetected(
        override val atNanos: Long,
        val verdict: FallVerdict,
    ) : EngineEvent

    data class Heartbeat(
        override val atNanos: Long,
        val state: EngineState,
        val samplesProcessed: Long,
        val droppedSamples: Long,
    ) : EngineEvent

    data class Degraded(
        override val atNanos: Long,
        val reason: String,
        val fatal: Boolean,
    ) : EngineEvent
}

fun interface EngineEventSink {
    fun onEngineEvent(event: EngineEvent)
}

data class ScoringProfile(

    val wFallImpactBand: Float = EngineTuning.wFallImpactBand,
    val wFallBroadPulse: Float = EngineTuning.wFallBroadPulse,
    val wFallLowFrequency: Float = EngineTuning.wFallLowFrequency,
    val wFallCoherentRotation: Float = EngineTuning.wFallCoherentRotation,
    val wFallPosture: Float = EngineTuning.wFallPosture,
    val wFallAltitude: Float = EngineTuning.wFallAltitude,
    val wFallGait: Float = EngineTuning.wFallGait,
    val wFallImmobility: Float = EngineTuning.wFallImmobility,
    val wFallRespiration: Float = EngineTuning.wFallRespiration,

    val wDropWeightlessness: Float = EngineTuning.wDropWeightlessness,
    val wDropDepthRatio: Float = EngineTuning.wDropDepthRatio,
    val wDropThinPulse: Float = EngineTuning.wDropThinPulse,
    val wDropSaturation: Float = EngineTuning.wDropSaturation,
    val wDropRebound: Float = EngineTuning.wDropRebound,
    val wDropHighFrequency: Float = EngineTuning.wDropHighFrequency,
    val wDropChaoticTumble: Float = EngineTuning.wDropChaoticTumble,
    val wDropNoGait: Float = EngineTuning.wDropNoGait,
    val wDropNoRespiration: Float = EngineTuning.wDropNoRespiration,

    val rampImpactPeakLoG: Float = EngineTuning.rampImpactPeakLoG,
    val rampImpactPeakHiG: Float = EngineTuning.rampImpactPeakHiG,
    val rampImpactExcessiveLoG: Float = EngineTuning.rampImpactExcessiveLoG,
    val rampImpactExcessiveHiG: Float = EngineTuning.rampImpactExcessiveHiG,

    val rigidPulseNanos: Long = EngineTuning.rigidPulseNanos,

    val humanPulseNanos: Long = EngineTuning.humanPulseNanos,
    val rampThinPulseLoNanos: Long = EngineTuning.rampThinPulseLoNanos,
    val rampThinPulseHiNanos: Long = EngineTuning.rampThinPulseHiNanos,
    val rampHighFreqLo: Float = EngineTuning.rampHighFreqLo,
    val rampHighFreqHi: Float = EngineTuning.rampHighFreqHi,
    val rampDropHighFreqLo: Float = EngineTuning.rampDropHighFreqLo,
    val rampDropHighFreqHi: Float = EngineTuning.rampDropHighFreqHi,
    val rampRotationLoDeg: Float = EngineTuning.rampRotationLoDeg,
    val rampRotationHiDeg: Float = EngineTuning.rampRotationHiDeg,
    val rampAxisWanderLoDeg: Float = EngineTuning.rampAxisWanderLoDeg,
    val rampAxisWanderHiDeg: Float = EngineTuning.rampAxisWanderHiDeg,
    val rampChaoticWanderLoDeg: Float = EngineTuning.rampChaoticWanderLoDeg,
    val rampChaoticWanderHiDeg: Float = EngineTuning.rampChaoticWanderHiDeg,
    val rampTumbleLoRadS: Float = EngineTuning.rampTumbleLoRadS,
    val rampTumbleHiRadS: Float = EngineTuning.rampTumbleHiRadS,
    val rampPostureLoDeg: Float = EngineTuning.rampPostureLoDeg,
    val rampPostureHiDeg: Float = EngineTuning.rampPostureHiDeg,
    val rampAltitudeLoM: Float = EngineTuning.rampAltitudeLoM,
    val rampAltitudeHiM: Float = EngineTuning.rampAltitudeHiM,
    val rampImmobilityLo: Float = EngineTuning.rampImmobilityLo,
    val rampImmobilityHi: Float = EngineTuning.rampImmobilityHi,
    val rampRespirationLo: Float = EngineTuning.rampRespirationLo,
    val rampRespirationHi: Float = EngineTuning.rampRespirationHi,
    val rampNoRespirationLo: Float = EngineTuning.rampNoRespirationLo,
    val rampNoRespirationHi: Float = EngineTuning.rampNoRespirationHi,
    val rampWeightlessLoG: Float = EngineTuning.rampWeightlessLoG,
    val rampWeightlessHiG: Float = EngineTuning.rampWeightlessHiG,
    val rampSaturationLo: Float = EngineTuning.rampSaturationLo,
    val rampSaturationHi: Float = EngineTuning.rampSaturationHi,
    val rampReboundLo: Float = EngineTuning.rampReboundLo,
    val rampReboundHi: Float = EngineTuning.rampReboundHi,
)

data class EngineConfig(

    val freefallEnterG: Float = EngineTuning.freefallEnterG,
    val freefallExitG: Float = EngineTuning.freefallExitG,
    val freefallMinDurationNanos: Long = EngineTuning.freefallMinDurationNanos,
    val freefallMaxDurationNanos: Long = EngineTuning.freefallMaxDurationNanos,
    val deepFreefallG: Float = EngineTuning.deepFreefallG,

    val slumpEntryEnabled: Boolean = EngineTuning.slumpEntryEnabled,
    val slumpTiltRateDegPerS: Float = EngineTuning.slumpTiltRateDegPerS,
    val slumpMinDurationNanos: Long = EngineTuning.slumpMinDurationNanos,
    val slumpSvmBandG: Float = EngineTuning.slumpSvmBandG,

    val impactMinPeakG: Float = EngineTuning.impactMinPeakG,
    val impactSearchWindowNanos: Long = EngineTuning.impactSearchWindowNanos,
    val impactAnalysisWindowNanos: Long = EngineTuning.impactAnalysisWindowNanos,

    val minPostureChangeDeg: Float = EngineTuning.minPostureChangeDeg,
    val minPressureDeltaHpa: Float = EngineTuning.minPressureDeltaHpa,
    val maxPressureLagNanos: Long = EngineTuning.maxPressureLagNanos,
    val minPressureRateHpaPerS: Float = EngineTuning.minPressureRateHpaPerS,

    val immobilityWindowNanos: Long = EngineTuning.immobilityWindowNanos,
    val immobilityAccelBandG: Float = EngineTuning.immobilityAccelBandG,
    val immobilityGyroLimitRadS: Float = EngineTuning.immobilityGyroLimitRadS,
    val immobilityRequiredRatio: Float = EngineTuning.immobilityRequiredRatio,

    val immobilityEvaluationPeriodNanos: Long = EngineTuning.immobilityEvaluationPeriodNanos,

    val fallConfidenceThreshold: Float = EngineTuning.fallConfidenceThreshold,
    val dropVetoThreshold: Float = EngineTuning.dropVetoThreshold,
    val scoring: ScoringProfile = ScoringProfile(),

    val cooldownNanos: Long = EngineTuning.cooldownNanos,
    val heartbeatPeriodNanos: Long = EngineTuning.heartbeatPeriodNanos,
    val ringBufferSeconds: Int = EngineTuning.ringBufferSeconds,

    val streamStaleNanos: Long = EngineTuning.streamStaleNanos,

    val minRateForPulseWidthHz: Float = EngineTuning.minRateForPulseWidthHz,

    val sensitivityProfile: SensitivityProfile = SensitivityProfile.BALANCED,
) {
    companion object {
        fun forProfile(profile: SensitivityProfile): EngineConfig = when (profile) {
            SensitivityProfile.LOW -> EngineConfig(
                freefallEnterG = EngineTuning.LOW.freefallEnterG,
                slumpTiltRateDegPerS = EngineTuning.LOW.slumpTiltRateDegPerS,
                impactMinPeakG = EngineTuning.LOW.impactMinPeakG,
                fallConfidenceThreshold = EngineTuning.LOW.fallConfidenceThreshold,
                sensitivityProfile = profile,
            )
            SensitivityProfile.BALANCED -> EngineConfig(sensitivityProfile = profile)
            SensitivityProfile.HIGH -> EngineConfig(
                freefallEnterG = EngineTuning.HIGH.freefallEnterG,
                slumpTiltRateDegPerS = EngineTuning.HIGH.slumpTiltRateDegPerS,
                impactMinPeakG = EngineTuning.HIGH.impactMinPeakG,
                minPostureChangeDeg = EngineTuning.HIGH.minPostureChangeDeg,
                fallConfidenceThreshold = EngineTuning.HIGH.fallConfidenceThreshold,
                sensitivityProfile = profile,
            )
            SensitivityProfile.FRAIL -> EngineConfig(
                freefallEnterG = EngineTuning.FRAIL.freefallEnterG,
                freefallMinDurationNanos = EngineTuning.FRAIL.freefallMinDurationNanos,
                slumpTiltRateDegPerS = EngineTuning.FRAIL.slumpTiltRateDegPerS,
                impactMinPeakG = EngineTuning.FRAIL.impactMinPeakG,
                minPostureChangeDeg = EngineTuning.FRAIL.minPostureChangeDeg,
                immobilityWindowNanos = EngineTuning.FRAIL.immobilityWindowNanos,
                fallConfidenceThreshold = EngineTuning.FRAIL.fallConfidenceThreshold,
                sensitivityProfile = profile,
            )
        }
    }
}

enum class SensitivityProfile { LOW, BALANCED, HIGH, FRAIL }

interface FallDetectionEngine {
    val state: EngineState
    val config: EngineConfig

    fun start(profile: DeviceSensorProfile, sink: EngineEventSink)

    fun onSample(sample: ImuSample)

    fun onTick(nowNanos: Long)

    fun notifyCancelled(atNanos: Long)

    fun reconfigure(config: EngineConfig)

    fun stop()

    fun snapshotRingBuffer(centreNanos: Long, beforeNanos: Long, afterNanos: Long): List<ImuSample>
}

interface FallDetectionEngineFactory {

    val id: String

    fun create(config: EngineConfig, timeSource: TimeSource, scheduler: Scheduler): FallDetectionEngine
}
