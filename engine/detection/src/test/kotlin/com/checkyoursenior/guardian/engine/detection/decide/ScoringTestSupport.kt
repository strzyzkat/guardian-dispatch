package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ScoringProfile
import com.checkyoursenior.guardian.engine.detection.featureVector

val ZERO_WEIGHTS = ScoringProfile(
    wFallImpactBand = 0f,
    wFallBroadPulse = 0f,
    wFallLowFrequency = 0f,
    wFallCoherentRotation = 0f,
    wFallPosture = 0f,
    wFallAltitude = 0f,
    wFallGait = 0f,
    wFallImmobility = 0f,
    wFallRespiration = 0f,
    wDropWeightlessness = 0f,
    wDropDepthRatio = 0f,
    wDropThinPulse = 0f,
    wDropSaturation = 0f,
    wDropRebound = 0f,
    wDropHighFrequency = 0f,
    wDropChaoticTumble = 0f,
    wDropNoGait = 0f,
    wDropNoRespiration = 0f,
)

const val FULL_RATE_HZ = 205f

const val TOLERANCE = 1e-4f

private const val MS = 1_000_000L

fun ms(value: Double): Long = (value * MS).toLong()

fun specFallExample(): FeatureVector = featureVector(
    freefallMinG = 0.41f,
    freefallDurationNanos = 310_000_000L,
    freefallDepthRatio = 0.0f,
    impactPeakG = 4.2f,
    impactPulseWidthNanos = 58_000_000L,
    impactJerk = 1.9e3f,
    saturatedSampleCount = 0,
    reboundPeakCount = 0,
    highFrequencyRatio = 0.12f,
    peakAngularRateRadS = 4.0f,
    totalRotationDeg = 74f,
    rotationAxisWanderDeg = 21f,
    postureChangeDeg = 81f,
    altitudeDropM = 1.12f,
    preFallGaitDetected = true,
    immobilityRatio = 0.93f,
    respirationBandEnergy = 0.07f,
)

fun specDropExample(): FeatureVector = featureVector(
    freefallMinG = 0.08f,
    freefallDurationNanos = 455_000_000L,
    freefallDepthRatio = 0.95f,
    impactPeakG = 31.5f,
    impactPulseWidthNanos = 4_000_000L,
    impactJerk = 2.1e4f,
    saturatedSampleCount = 6,
    reboundPeakCount = 2,
    highFrequencyRatio = 0.62f,
    peakAngularRateRadS = 12f,
    totalRotationDeg = 120f,
    rotationAxisWanderDeg = 71f,
    postureChangeDeg = 96f,
    altitudeDropM = 0.98f,
    preFallGaitDetected = false,
    immobilityRatio = 0.99f,
    respirationBandEnergy = 0.0f,
)
