package com.checkyoursenior.guardian.model.incident

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IncidentExportRecordTest {
    @Test
    fun `the record survives the round trip, sentinels and all`() {
        val encoded = IncidentExportRecords.encode(RECORD)

        assertEquals(RECORD, IncidentExportRecords.decode(encoded))
    }

    @Test
    fun `CONTRACT a verdict full of NaN encodes rather than throwing`() {
        val encoded = IncidentExportRecords.encode(RECORD)

        assertTrue(encoded.contains("NaN"), "expected the sentinels in the file:\n$encoded")
        assertTrue(IncidentExportRecords.decode(encoded).verdict.features.freefallMinG.isNaN())
    }

    @Test
    fun `the file a person is about to share is one they can read`() {
        val encoded = IncidentExportRecords.encode(RECORD)

        assertTrue(encoded.contains("\n"), "expected pretty-printed JSON, got:\n$encoded")
        assertTrue(encoded.contains("\"incidentId\": \"incident-1\""))
    }

    @Test
    fun `a file from a later version decodes rather than failing the export`() {
        val fromTheFuture = IncidentExportRecords.encode(RECORD)
            .replaceFirst("{", "{\n  \"somethingAddedLater\": 7,")

        assertEquals(RECORD, IncidentExportRecords.decode(fromTheFuture))
    }

    @Test
    fun `the format version is stated in the file, not inferred from it`() {
        assertTrue(IncidentExportRecords.encode(RECORD).contains("\"format\": 1"))
        assertTrue(
            IncidentExportRecords.encode(RECORD.copy(traceFileName = null))
                .contains("\"traceFileName\": null"),
        )
    }

    private companion object {
        val RECORD = IncidentExportRecord(
            incidentId = "incident-1",
            outcome = IncidentOutcome.DISPATCHED.name,
            detectedAtEpochMillis = 1_760_000_000_000L,
            impactEpochMillis = 1_759_999_996_000L,
            verdict = unmeasuredFall().toRecord(),
            deviceProfileId = "pixel-6-imu-v1",
            batteryPercent = 61,
            traceFileName = "1000-incident-1.imut",
        )

        fun unmeasuredFall(): FallVerdict = FallVerdict(
            isFall = true,
            features = FeatureVector(
                freefallMinG = Float.NaN,
                freefallDurationNanos = -1L,
                freefallDepthRatio = Float.NaN,
                impactPeakG = Float.NaN,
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
                preFallGaitDetected = false,
                preFallStepCount = -1,
                postImpactActivityG = Float.NaN,
                immobilityRatio = Float.NaN,
                respirationBandEnergy = Float.NaN,
                fallConfidence = Float.NaN,
                dropConfidence = Float.NaN,
            ),
            suppressionReason = null,
            impactTimestampNanos = 9_395_000_000L,
            decidedAtNanos = 25_200_000_000L,
            explanation = "FALL",
        )
    }
}
