package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.FreefallEpisode
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.ImpactAnalysis

object FeatureExtractor {
    @Suppress("LongParameterList")
    fun extract(
        freefall: FreefallEpisode?,
        impact: ImpactAnalysis,
        rotation: RotationAnalysis,
        postureChangeDeg: Float,
        altitude: AltitudeAnalysis,
        gait: GaitAnalysis,
        immobility: ImmobilityAnalysis?,
        preFallStepCount: Int,
    ): FeatureVector = FeatureVector(
        freefallMinG = freefall?.minG ?: Float.NaN,
        freefallDurationNanos = freefall?.durationNanos ?: FeatureVectors.UNMEASURABLE_LONG,
        freefallDepthRatio = freefall?.depthRatio ?: Float.NaN,

        impactPeakG = impact.peakG,
        impactDelayNanos = impact.delayNanos,
        impactPulseWidthNanos = impact.pulseWidthNanos,
        impactJerk = impact.jerk,
        saturatedSampleCount = impact.saturatedSampleCount,
        impactEnergy = impact.energy,
        reboundPeakCount = impact.reboundPeakCount,
        highFrequencyRatio = impact.highFrequencyRatio,

        peakAngularRateRadS = rotation.peakAngularRateRadS,
        rotationAxisWanderDeg = rotation.axisWanderDeg,
        totalRotationDeg = rotation.totalRotationDeg,

        postureChangeDeg = postureChangeDeg,

        pressureDeltaHpa = altitude.pressureDeltaHpa,
        altitudeDropM = altitude.altitudeDropM,
        pressureRateHpaPerS = altitude.pressureRateHpaPerS,

        preFallGaitDetected = gait.detected,
        preFallStepCount = preFallStepCount,
        postImpactActivityG = immobility?.postImpactActivityG ?: Float.NaN,
        immobilityRatio = immobility?.immobilityRatio ?: Float.NaN,
        respirationBandEnergy = immobility?.respirationBandEnergy ?: Float.NaN,

        fallConfidence = Float.NaN,
        dropConfidence = Float.NaN,
    )
}
