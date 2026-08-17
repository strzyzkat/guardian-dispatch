package com.checkyoursenior.guardian.model.incident

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.SuppressionReason
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnresolvedIncidentTest {
    @Test
    fun every_field_of_the_verdict_survives_the_round_trip() {
        val restored = decode(UnresolvedIncidents.encode(INCIDENT))

        assertEquals(INCIDENT, restored)
        assertEquals(VERDICT, restored?.verdict?.toVerdict())
    }

    @Test
    fun the_contract_sentinels_for_unmeasurable_features_survive() {
        val unmeasured = VERDICT.copy(
            features = FEATURES.copy(
                freefallMinG = Float.NaN,
                freefallDurationNanos = -1L,
                impactPulseWidthNanos = -1L,
                peakAngularRateRadS = Float.NaN,
                pressureDeltaHpa = Float.NaN,
                altitudeDropM = Float.NaN,
                pressureRateHpaPerS = Float.NaN,
                preFallStepCount = -1,
                respirationBandEnergy = Float.NaN,
            ),
        )

        val restored = decode(UnresolvedIncidents.encode(INCIDENT.copy(verdict = unmeasured.toRecord())))
            ?.verdict
            ?.toVerdict()

        assertTrue(restored!!.features.freefallMinG.isNaN())
        assertTrue(restored.features.peakAngularRateRadS.isNaN())
        assertTrue(restored.features.pressureDeltaHpa.isNaN())
        assertTrue(restored.features.altitudeDropM.isNaN())
        assertTrue(restored.features.pressureRateHpaPerS.isNaN())
        assertTrue(restored.features.respirationBandEnergy.isNaN())
        assertEquals(-1L, restored.features.freefallDurationNanos)
        assertEquals(-1L, restored.features.impactPulseWidthNanos)
        assertEquals(-1, restored.features.preFallStepCount)
    }

    @Test
    fun the_mirror_carries_every_feature_the_contract_declares() {
        val written = Json.parseToJsonElement(UnresolvedIncidents.encode(INCIDENT))
            .jsonObject
            .getValue("verdict")
            .jsonObject
            .getValue("features")
            .jsonObject

        assertEquals(FeatureVector.FIELD_COUNT, written.size)
    }

    @Test
    fun a_suppression_reason_survives_by_name_and_an_unknown_one_decodes_to_null() {
        val suppressed = VERDICT.copy(suppressionReason = SuppressionReason.LOW_CONFIDENCE)

        assertEquals(SuppressionReason.LOW_CONFIDENCE, suppressed.toRecord().toVerdict().suppressionReason)
        val fromTheFuture = VERDICT.toRecord().copy(suppressionReason = "RETIRED_IN_A_LATER_VERSION")
        assertNull(fromTheFuture.toVerdict().suppressionReason)
    }

    @Test
    fun a_record_written_by_a_later_version_still_resumes_a_countdown() {
        val fromALaterVersion = UnresolvedIncidents.encode(INCIDENT)
            .replaceFirst("{", "{\"tracePath\":\"/traces/incident-14000000000.imut\",")

        assertEquals(INCIDENT, decode(fromALaterVersion))
    }

    @Test
    fun unreadable_json_decodes_to_null_rather_than_throwing() {
        assertNull(decode("{\"incidentId\":"))
        assertNull(decode(""))
        assertEquals(2, unreadable.size, "and said what was wrong with it")
    }

    private val unreadable = mutableListOf<Exception>()

    private fun decode(encoded: String) = UnresolvedIncidents.decode(encoded) { unreadable += it }

    private companion object {
        val FEATURES = FeatureVector(
            freefallMinG = 0.11f,
            freefallDurationNanos = 12L,
            freefallDepthRatio = 0.13f,
            impactPeakG = 14.4f,
            impactDelayNanos = 15L,
            impactPulseWidthNanos = 16L,
            impactJerk = 17.7f,
            saturatedSampleCount = 18,
            impactEnergy = 19.9f,
            reboundPeakCount = 20,
            highFrequencyRatio = 0.21f,
            peakAngularRateRadS = 22.2f,
            rotationAxisWanderDeg = 23.3f,
            totalRotationDeg = 24.4f,
            postureChangeDeg = 25.5f,
            pressureDeltaHpa = 26.6f,
            altitudeDropM = 27.7f,
            pressureRateHpaPerS = 28.8f,
            preFallGaitDetected = true,
            preFallStepCount = 30,
            postImpactActivityG = 31.1f,
            immobilityRatio = 0.32f,
            respirationBandEnergy = 33.3f,
            fallConfidence = 0.34f,
            dropConfidence = 0.35f,
        )

        val VERDICT = FallVerdict(
            isFall = true,
            features = FEATURES,
            suppressionReason = null,
            impactTimestampNanos = 4_000_000_000L,
            decidedAtNanos = 14_000_000_000L,
            explanation = "fall: pulse 62ms, posture 74deg, immobile 0.93",
        )

        val INCIDENT = UnresolvedIncident(
            incidentId = "incident-14000000000",
            startedAtEpochMillis = 1_760_000_000_000L,
            impactEpochMillis = 1_759_999_990_000L,
            verdict = VERDICT.toRecord(),
        )
    }
}
