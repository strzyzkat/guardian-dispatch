package com.checkyoursenior.guardian.data.persistence

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.data.persistence.entity.SettingsEntity

internal object Fixtures {
    const val INCIDENT_ID: String = "incident-1"

    const val IMPACT_EPOCH_MILLIS: Long = 1_785_400_260_000L

    const val COUNTDOWN_DELAY_MILLIS: Long = 120L

    const val DETECTED_AT_EPOCH_MILLIS: Long = IMPACT_EPOCH_MILLIS + COUNTDOWN_DELAY_MILLIS

    @Suppress("LongMethod")
    fun features(
        fallConfidence: Float = Float.NaN,
        dropConfidence: Float = Float.NaN,
        impactPeakG: Float = Float.NaN,
        immobilityRatio: Float = Float.NaN,
        preFallGaitDetected: Boolean = false,
        preFallStepCount: Int = -1,
    ): FeatureVector = FeatureVector(
        freefallMinG = Float.NaN,
        freefallDurationNanos = -1L,
        freefallDepthRatio = Float.NaN,
        impactPeakG = impactPeakG,
        impactDelayNanos = -1L,
        impactPulseWidthNanos = -1L,
        impactJerk = Float.NaN,
        saturatedSampleCount = -1,
        impactEnergy = Float.NaN,
        reboundPeakCount = -1,
        highFrequencyRatio = Float.NaN,
        peakAngularRateRadS = Float.NaN,
        rotationAxisWanderDeg = Float.NaN,
        totalRotationDeg = Float.NaN,
        postureChangeDeg = Float.NaN,
        pressureDeltaHpa = Float.NaN,
        altitudeDropM = Float.NaN,
        pressureRateHpaPerS = Float.NaN,
        preFallGaitDetected = preFallGaitDetected,
        preFallStepCount = preFallStepCount,
        postImpactActivityG = Float.NaN,
        immobilityRatio = immobilityRatio,
        respirationBandEnergy = Float.NaN,
        fallConfidence = fallConfidence,
        dropConfidence = dropConfidence,
    )

    fun verdict(
        isFall: Boolean = true,
        suppressionReason: SuppressionReason? = null,
        features: FeatureVector = features(
            fallConfidence = 0.97f,
            dropConfidence = 0.00f,
            impactPeakG = 4.2f,
            immobilityRatio = 1.00f,
            preFallGaitDetected = true,
        ),
        impactTimestampNanos: Long = 9_395_000_000L,
        decidedAtNanos: Long = 25_200_000_000L,
        explanation: String = "FALL  conf=0.97 drop=0.00 | imp 4.2g w=55ms | imm 1.00",
    ): FallVerdict = FallVerdict(
        isFall = isFall,
        features = features,
        suppressionReason = suppressionReason,
        impactTimestampNanos = impactTimestampNanos,
        decidedAtNanos = decidedAtNanos,
        explanation = explanation,
    )

    fun geoFix(
        accuracyMetres: Float = 12.4f,
        isStale: Boolean = false,
        altitudeMetres: Double? = 118.5,
        provider: String = "fused",
    ): GeoFix = GeoFix(
        latitude = 52.2297,
        longitude = 21.0122,
        accuracyMetres = accuracyMetres,
        epochMillis = IMPACT_EPOCH_MILLIS + 4_000L,
        altitudeMetres = altitudeMetres,
        provider = provider,
        isStale = isStale,
    )

    fun vitals(
        available: Boolean = true,
        heartRateBpmBefore: Int? = 71,
        heartRateBpmAfter: Int? = 126,
        heartRateSamplesAfter: List<Int> = listOf(126),
        stepsInPriorHour: Long? = 4_120L,
        unavailableReason: String? = null,
    ): VitalsSnapshot = VitalsSnapshot(
        heartRateBpmBefore = heartRateBpmBefore,
        heartRateBpmAfter = heartRateBpmAfter,
        heartRateSamplesAfter = heartRateSamplesAfter,
        stepsInPriorHour = stepsInPriorHour,
        available = available,
        unavailableReason = unavailableReason,
    )

    fun snapshot(
        incidentId: String = INCIDENT_ID,
        verdict: FallVerdict = verdict(),
        location: GeoFix? = geoFix(),
        vitals: VitalsSnapshot = vitals(),
        batteryPercent: Int = 61,
        deviceProfileId: String = "pixel-6-api-34",
        tracePath: String? = null,
    ): IncidentSnapshot = IncidentSnapshot(
        incidentId = incidentId,
        verdict = verdict,
        impactEpochMillis = IMPACT_EPOCH_MILLIS,
        location = location,
        vitals = vitals,
        batteryPercent = batteryPercent,
        deviceProfileId = deviceProfileId,
        tracePath = tracePath,
    )

    fun settings(
        sensitivityProfile: String = "BALANCED",
        countdownSeconds: Int = 30,
    ): SettingsEntity = SettingsEntity(
        sensitivityProfile = sensitivityProfile,
        countdownSeconds = countdownSeconds,
        sirenVolumePercent = 100,
        dormancyEnabled = true,
        monitoringEnabled = false,
        languageTag = null,
        subjectName = "Halina",
    )

    fun target(
        id: String = "contact-ala",
        displayName: String = "Ala",
        channel: DispatchChannel = DispatchChannel.SMS,
        address: String = "+48123456789",
        priority: Int = 0,
    ): DispatchTarget = DispatchTarget(
        id = id,
        displayName = displayName,
        channel = channel,
        address = address,
        priority = priority,
    )

    fun dispatchResult(
        target: DispatchTarget = target(),
        success: Boolean = true,
        detail: String = "sent, 2 segments",
        attemptedAtEpochMillis: Long = DETECTED_AT_EPOCH_MILLIS + 30_000L,
    ): DispatchResult = DispatchResult(
        target = target,
        success = success,
        detail = detail,
        attemptedAtEpochMillis = attemptedAtEpochMillis,
    )
}
