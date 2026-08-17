package com.checkyoursenior.guardian.data.persistence.entity

import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.data.persistence.Fixtures
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncidentAndRejectionMappingTest {
    @Test
    fun `every outcome is storable and reads back as itself`() {
        IncidentOutcome.entries.forEach { outcome ->
            val row = Fixtures.snapshot().toEntity(outcome, Fixtures.DETECTED_AT_EPOCH_MILLIS)

            assertEquals(outcome.name, row.outcome)
            assertEquals(outcome, row.outcomeOrNull())
        }
    }

    @Test
    fun `an outcome this build does not know is not guessed at`() {
        val row = Fixtures.snapshot()
            .toEntity(IncidentOutcome.DISPATCHED, 1L)
            .copy(outcome = "ESCALATED_TO_A_CONSTANT_THAT_DOES_NOT_EXIST_YET")

        assertNull(row.outcomeOrNull())
    }

    @Test
    fun `the countdown instant and the impact instant are kept apart`() {
        val row = Fixtures.snapshot().toEntity(
            outcome = IncidentOutcome.DISPATCHED,
            detectedAtEpochMillis = Fixtures.DETECTED_AT_EPOCH_MILLIS,
        )

        assertEquals(Fixtures.IMPACT_EPOCH_MILLIS, row.impactEpochMillis)
        assertEquals(Fixtures.DETECTED_AT_EPOCH_MILLIS, row.detectedAtEpochMillis)
        assertEquals(
            Fixtures.COUNTDOWN_DELAY_MILLIS,
            row.detectedAtEpochMillis - row.impactEpochMillis,
        )
    }

    @Test
    fun `a trace path travels with the incident when there is one`() {
        val withTrace = Fixtures.snapshot(tracePath = "traces/2026-07-30T06-31-00.imut")

        val row = withTrace.toEntity(IncidentOutcome.DISPATCHED, 1L)

        assertEquals("traces/2026-07-30T06-31-00.imut", row.tracePath)
        assertEquals(withTrace, row.toSnapshot())
    }

    @Test
    fun `a rejection carries its reason as a column and its verdict whole`() {
        val verdict = Fixtures.verdict(
            isFall = false,
            suppressionReason = SuppressionReason.IMPACT_TOO_WEAK,
        )

        val row = verdict.toRejectedCandidateEntity(rejectedAtEpochMillis = 42L)

        assertEquals(42L, row.rejectedAtEpochMillis)
        assertEquals(SuppressionReason.IMPACT_TOO_WEAK.name, row.suppressionReason)
        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, row.suppressionReasonOrNull())
        assertEquals(verdict, row.toVerdict())
        assertNull("no trace unless a dump wrote one", row.tracePath)
    }

    @Test
    fun `every suppression reason the contract has can be stored and read back`() {
        SuppressionReason.entries.forEach { reason ->
            val row = Fixtures.verdict(isFall = false, suppressionReason = reason)
                .toRejectedCandidateEntity(rejectedAtEpochMillis = 1L)

            assertEquals(reason, row.suppressionReasonOrNull())
        }
    }

    @Test
    fun `a suppression reason this build does not know is not guessed at`() {
        val row = Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.LOW_CONFIDENCE)
            .toRejectedCandidateEntity(rejectedAtEpochMillis = 1L)
            .copy(suppressionReason = "A_REASON_FROM_A_LATER_CONTRACT")

        assertNull(row.suppressionReasonOrNull())
    }
}
