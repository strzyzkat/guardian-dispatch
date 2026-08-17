package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.FeatureVector

object FeatureVectors {
    fun unmeasurable(): FeatureVector = FeatureVector(
        freefallMinG = Float.NaN,
        freefallDurationNanos = UNMEASURABLE_LONG,
        freefallDepthRatio = Float.NaN,
        impactPeakG = Float.NaN,
        impactDelayNanos = UNMEASURABLE_LONG,
        impactPulseWidthNanos = UNMEASURABLE_LONG,
        impactJerk = Float.NaN,
        saturatedSampleCount = UNMEASURABLE_INT,
        impactEnergy = Float.NaN,
        reboundPeakCount = UNMEASURABLE_INT,
        highFrequencyRatio = Float.NaN,
        peakAngularRateRadS = Float.NaN,
        rotationAxisWanderDeg = Float.NaN,
        totalRotationDeg = Float.NaN,
        postureChangeDeg = Float.NaN,
        pressureDeltaHpa = Float.NaN,
        altitudeDropM = Float.NaN,
        pressureRateHpaPerS = Float.NaN,
        preFallGaitDetected = false,
        preFallStepCount = UNMEASURABLE_INT,
        postImpactActivityG = Float.NaN,
        immobilityRatio = Float.NaN,
        respirationBandEnergy = Float.NaN,
        fallConfidence = Float.NaN,
        dropConfidence = Float.NaN,
    )

    const val UNMEASURABLE_LONG: Long = -1L

    const val UNMEASURABLE_INT: Int = -1

    fun isUnmeasurable(value: Float): Boolean = value.isNaN()

    fun isUnmeasurable(value: Long): Boolean = value == UNMEASURABLE_LONG

    fun isUnmeasurable(value: Int): Boolean = value == UNMEASURABLE_INT
}
