package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.data.persistence.DispatchAttempt
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.emergency.dispatch.RecordedDispatch
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IncidentHistoryTest {
    private val repository = RecordingRepository()

    private val scheduler = StandardTestDispatcher()

    private val scope = TestScope(scheduler)

    private fun history(snapshot: IncidentSnapshot? = SNAPSHOT) = RepositoryIncidentHistory(
        repository = repository,
        snapshots = { snapshot },
        wallClock = { NOW },
        scope = scope,
    )

    @Test
    fun `the caller is not made to wait for a database`() = runTest {
        history().record("incident-1", IncidentOutcome.DISPATCHED)

        assertEquals("nothing has run yet", emptyList<String>(), repository.calls)

        scope.advanceUntilIdle()

        assertEquals(listOf("record incident-1 DISPATCHED at $NOW"), repository.calls)
    }

    @Test
    fun `an outcome for an incident nothing is known about is dropped, not written as nulls`() =
        runTest {
            history(snapshot = null).record("incident-1", IncidentOutcome.CANCELLED)

            scope.advanceUntilIdle()

            assertEquals(emptyList<String>(), repository.calls)
        }

    @Test
    fun `a rejection is dated when it happened, not when the queue got to it`() = runTest {
        history().recordRejection(VERDICT)

        scope.advanceUntilIdle()

        assertEquals(listOf("reject at $NOW"), repository.calls)
    }

    @Test
    fun `a refused fall is written from the caller's payload, not from a lookup that would fail`() =
        runTest {
            history(snapshot = null).recordRefusal(REFUSED, LIVE_INCIDENT_ID, REFUSAL_REASON)

            assertEquals("nothing has run yet", emptyList<String>(), repository.calls)

            scope.advanceUntilIdle()

            assertEquals(
                "the two columns version 2 added travel beside the snapshot, because the contract's " +
                    "type cannot carry a second incident's id",
                listOf("refuse incident-2 for $LIVE_INCIDENT_ID as $REFUSAL_REASON at $NOW"),
                repository.calls,
            )
        }

    @Test
    fun `the cause the dispatcher gave is what is written down`() = runTest {
        history().recordDispatch(
            "incident-1",
            "ALERT",
            attemptNumber = 1,
            results = listOf(RecordedDispatch(RESULT, DispatchReason.RATE_LIMITED)),
        )
        scope.advanceUntilIdle()

        assertEquals(listOf("dispatch incident-1 ALERT #1 x1 [RATE_LIMITED]"), repository.calls)
    }

    @Test
    fun `a round of dispatch results is written without the dispatcher waiting for it`() = runTest {
        history().recordDispatch("incident-1", "ALERT", attemptNumber = 2, results = listOf(ATTEMPT))

        assertEquals("nothing has run yet", emptyList<String>(), repository.calls)

        scope.advanceUntilIdle()

        assertEquals(listOf("dispatch incident-1 ALERT #2 x1 [SENT]"), repository.calls)
    }

    @Test
    fun `the round is copied, so the dispatcher's next round cannot rewrite the last one`() =
        runTest {
            val mutable = mutableListOf(ATTEMPT)

            history().recordDispatch("incident-1", "ALERT", attemptNumber = 1, results = mutable)
            mutable += ATTEMPT

            scope.advanceUntilIdle()

            assertEquals(listOf("dispatch incident-1 ALERT #1 x1 [SENT]"), repository.calls)
        }

    @Test
    fun `a trace is linked without the write that produced it waiting for a database`() = runTest {
        history().attachTrace("incident-1", TRACE_PATH)

        assertEquals("nothing has run yet", emptyList<String>(), repository.calls)

        scope.advanceUntilIdle()

        assertEquals(listOf("attach $TRACE_PATH to incident-1"), repository.calls)
    }

    @Test
    fun `a suppressed drop carries the instant its caller measured, not this queue's`() = runTest {
        history().recordSuppressedDrop(VERDICT, DROP_REJECTED_AT, TRACE_PATH)

        scope.advanceUntilIdle()

        assertEquals(listOf("reject at $DROP_REJECTED_AT trace $TRACE_PATH"), repository.calls)
    }

    @Test
    fun `the inert default writes nothing and does not need a scope`() {
        IncidentHistory.None.record("incident-1", IncidentOutcome.DISPATCHED)
        IncidentHistory.None.recordRejection(VERDICT)
        IncidentHistory.None.recordSuppressedDrop(VERDICT, DROP_REJECTED_AT, TRACE_PATH)
        IncidentHistory.None.attachTrace("incident-1", TRACE_PATH)
        IncidentHistory.None.recordRefusal(REFUSED, LIVE_INCIDENT_ID, REFUSAL_REASON)
        IncidentHistory.None.recordDispatch("incident-1", "ALERT", 1, listOf(ATTEMPT))

        assertTrue(repository.calls.isEmpty())
    }

    private class RecordingRepository : IncidentRepository by IncidentRepository.None {
        val calls = mutableListOf<String>()

        override suspend fun record(
            snapshot: IncidentSnapshot,
            outcome: IncidentOutcome,
            detectedAtEpochMillis: Long,
        ): Boolean {
            calls += "record ${snapshot.incidentId} ${outcome.name} at $detectedAtEpochMillis"
            return true
        }

        override suspend fun recordDispatch(
            incidentId: String,
            alertKind: String,
            attemptNumber: Int,
            results: List<DispatchAttempt>,
        ): Boolean {
            calls += "dispatch $incidentId $alertKind #$attemptNumber " +
                "x${results.size} ${results.map { it.reason }}"
            return true
        }

        override suspend fun recordRejection(
            verdict: FallVerdict,
            rejectedAtEpochMillis: Long,
            tracePath: String?,
        ): Boolean {
            calls += "reject at $rejectedAtEpochMillis" + tracePath?.let { " trace $it" }.orEmpty()
            return true
        }

        override suspend fun recordRefusal(
            snapshot: IncidentSnapshot,
            refusedAtEpochMillis: Long,
            liveIncidentId: String,
            refusalReason: String,
        ): Boolean {
            calls += "refuse ${snapshot.incidentId} for $liveIncidentId as $refusalReason " +
                "at $refusedAtEpochMillis"
            return true
        }

        override suspend fun attachTrace(incidentId: String, tracePath: String?): Boolean {
            calls += "attach $tracePath to $incidentId"
            return true
        }
    }

    private companion object {
        const val NOW = 1_760_000_000_000L

        const val DROP_REJECTED_AT = 1_759_999_000_000L
        const val TRACE_PATH = "/files/traces/1769000000000-incident_1.imut"

        const val LIVE_INCIDENT_ID = "incident-1"
        const val REFUSAL_REASON = "COUNTDOWN_LIVE"
        val VERDICT: FallVerdict = verdict(isFall = false)

        val RESULT: DispatchResult = DispatchResult(
            target = contact("ala"),
            success = true,
            detail = "sent",
            attemptedAtEpochMillis = NOW,
        )

        val ATTEMPT: RecordedDispatch = RecordedDispatch(RESULT, DispatchReason.SENT)

        val SNAPSHOT: IncidentSnapshot = IncidentSnapshot(
            incidentId = "incident-1",
            verdict = verdict(isFall = true),
            impactEpochMillis = NOW - 4_000,
            location = geoFix(),
            vitals = VitalsSnapshot(available = false),
            batteryPercent = 61,
            deviceProfileId = "test-device",
        )

        val REFUSED: IncidentSnapshot = SNAPSHOT.copy(
            incidentId = "incident-2",
            location = null,
            vitals = VitalsSnapshot(available = false, unavailableReason = "no countdown ran"),
        )
    }
}
