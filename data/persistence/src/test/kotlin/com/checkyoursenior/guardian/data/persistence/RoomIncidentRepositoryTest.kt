package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.outcomeOrNull
import com.checkyoursenior.guardian.data.persistence.entity.suppressionReasonOrNull
import com.checkyoursenior.guardian.data.persistence.entity.toSnapshot
import com.checkyoursenior.guardian.data.persistence.security.DeferredOpenHelperFactory
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomIncidentRepositoryTest {
    private lateinit var db: GuardianDatabase

    private lateinit var repository: RoomIncidentRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        repository = RoomIncidentRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a confirmed fall is a row, and the outcome it ends with replaces the one it started with`() =
        runTest {
            val snapshot = Fixtures.snapshot()

            assertTrue(repository.record(snapshot, IncidentOutcome.COUNTING, DETECTED_AT))
            assertEquals(IncidentOutcome.COUNTING, db.incidents().byId(snapshot.incidentId)?.outcomeOrNull())

            assertTrue(repository.record(snapshot, IncidentOutcome.DISPATCHED, DETECTED_AT))

            assertEquals(1, db.incidents().count())
            val row = requireNotNull(db.incidents().byId(snapshot.incidentId))
            assertEquals(IncidentOutcome.DISPATCHED, row.outcomeOrNull())
            assertEquals("the payload is unchanged by the outcome", snapshot, row.toSnapshot())
        }

    @Test
    fun `every outcome is storable, including the two that mean nobody was told`() = runTest {
        IncidentOutcome.entries.forEach { outcome ->
            val snapshot = Fixtures.snapshot(incidentId = "inc-${outcome.name}")
            assertTrue(outcome.name, repository.record(snapshot, outcome, DETECTED_AT))
            assertEquals(outcome, db.incidents().byId(snapshot.incidentId)?.outcomeOrNull())
        }

        assertEquals(IncidentOutcome.entries.size, db.incidents().count())
    }

    @Test
    fun `a REFUSED fall's reduced payload survives the round trip, nulls and all`() = runTest {
        val snapshot = Fixtures.snapshot(
            incidentId = "incident-refused",
            location = null,
            vitals = Fixtures.vitals(
                available = false,
                heartRateBpmBefore = null,
                heartRateBpmAfter = null,
                heartRateSamplesAfter = emptyList(),
                stepsInPriorHour = null,
                unavailableReason = "no countdown ran for this fall",
            ),
        )

        assertTrue(repository.recordRefusal(snapshot, DETECTED_AT, LIVE_INCIDENT_ID, REFUSAL_REASON))

        val row = requireNotNull(db.incidents().byId("incident-refused"))
        assertEquals(IncidentOutcome.REFUSED, row.outcomeOrNull())
        assertNull("no fix was searched for, and null is the truthful answer", row.location)
        assertEquals(snapshot, row.toSnapshot())
    }

    @Test
    fun `a refused fall records which incident held the countdown, and why`() = runTest {
        val snapshot = Fixtures.snapshot(incidentId = "incident-refused")

        repository.recordRefusal(snapshot, DETECTED_AT, LIVE_INCIDENT_ID, REFUSAL_REASON)

        val row = requireNotNull(db.incidents().byId("incident-refused"))
        assertEquals(LIVE_INCIDENT_ID, row.liveIncidentId)
        assertEquals(REFUSAL_REASON, row.refusalReason)
        assertEquals("and the outcome is not the caller's to choose", IncidentOutcome.REFUSED, row.outcomeOrNull())
    }

    @Test
    fun `the two columns are null for every outcome that is not a refusal`() = runTest {
        IncidentOutcome.entries.filterNot { it == IncidentOutcome.REFUSED }.forEach { outcome ->
            repository.record(Fixtures.snapshot(incidentId = "incident-$outcome"), outcome, DETECTED_AT)

            val row = requireNotNull(db.incidents().byId("incident-$outcome"))
            assertNull("$outcome", row.liveIncidentId)
            assertNull("$outcome", row.refusalReason)
        }
    }

    @Test
    fun `the row is readable by id, outcome and all, where the snapshot cannot carry it`() =
        runTest {
            val snapshot = Fixtures.snapshot()
            repository.record(snapshot, IncidentOutcome.CANCELLED, DETECTED_AT)

            val row = requireNotNull(repository.rowFor(snapshot.incidentId))

            assertEquals(IncidentOutcome.CANCELLED, row.outcomeOrNull())
            assertEquals(DETECTED_AT, row.detectedAtEpochMillis)
            assertNull("and an id nothing wrote is null, not an exception", repository.rowFor("nope"))
        }

    @Test
    fun `a second round of attempts is new rows, so a failed first attempt is still in the history`() =
        runTest {
            val snapshot = Fixtures.snapshot()
            repository.record(snapshot, IncidentOutcome.DISPATCHED, DETECTED_AT)

            assertTrue(repository.recordDispatch(snapshot.incidentId, "FALL", 1, listOf(failed(), sent())))
            assertTrue(repository.recordDispatch(snapshot.incidentId, "FALL", 2, listOf(sent())))

            val rows = db.dispatchResults().forIncident(snapshot.incidentId)
            assertEquals(3, rows.size)
            assertEquals(listOf(1, 1, 2), rows.map { it.attemptNumber })
            assertEquals(
                "'the phone whose radio is failing' needs the failure to survive the retry",
                listOf(false, true, true),
                rows.map { it.success },
            )
        }

    @Test
    fun `a rejection is kept, and the twenty-first pushes out the first`() = runTest {
        repeat(21) { i ->
            assertTrue(repository.recordRejection(Fixtures.verdict(isFall = false), rejectedAtEpochMillis = 1_000L + i))
        }

        assertEquals("bound holds without a scheduled sweep", 20, db.rejectedCandidates().count())
        assertEquals(
            "and it is the oldest that went",
            (2..21).map { 1_000L + it - 1 }.sorted(),
            db.rejectedCandidates().newest(50).map { it.rejectedAtEpochMillis }.sorted(),
        )
    }

    @Test
    fun `a suppressed candidate keeps the reason the engine refused it for`() = runTest {
        repository.recordRejection(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP),
            rejectedAtEpochMillis = 1_000L,
        )

        val row = db.rejectedCandidates().newest(1).single()
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, row.suppressionReasonOrNull())
        assertEquals("the whole promise of the product is this distinction", 0, db.incidents().count())
    }

    @Test
    fun `a persisted incident answers with the payload an alert is composed from`() = runTest {
        val snapshot = Fixtures.snapshot()
        repository.record(snapshot, IncidentOutcome.COUNTING, DETECTED_AT)

        assertEquals(snapshot, repository.snapshotFor(snapshot.incidentId))
        assertNull("and an id nothing was written for is null, not an empty snapshot", repository.snapshotFor("nope"))
    }

    @Test
    fun `history is newest first`() = runTest {
        repository.record(Fixtures.snapshot(incidentId = "old"), IncidentOutcome.CANCELLED, 1_000L)
        repository.record(Fixtures.snapshot(incidentId = "new"), IncidentOutcome.DISPATCHED, 2_000L)

        assertEquals(listOf("new", "old"), repository.newest(10)?.map { it.incidentId })
        assertEquals(listOf("new"), repository.newest(1)?.map { it.incidentId })
    }

    @Test
    fun `the 365-day sweep takes an incident's dispatch results with it`() = runTest {
        val old = Fixtures.snapshot(incidentId = "old")
        repository.record(
            old,
            IncidentOutcome.DISPATCHED,
            detectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS - 1,
        )
        repository.recordDispatch(old.incidentId, "FALL", 1, listOf(sent()))
        val fresh = Fixtures.snapshot(incidentId = "fresh")
        repository.record(fresh, IncidentOutcome.DISPATCHED, detectedAtEpochMillis = NOW)
        assertEquals(2, db.incidents().count())

        assertEquals(1, repository.sweepRetention(NOW))

        assertEquals(listOf("fresh"), repository.newest(10)?.map { it.incidentId })
        assertEquals(
            "the cascade, which is what makes this one statement a process death cannot land inside",
            0,
            db.dispatchResults().count(),
        )
    }

    @Test
    fun `the twenty-row cap stops at the candidates, and incidents are not trimmed`() =
        runTest {
            val beyondTheCap = RejectedCandidateEntity.RETAINED_ROWS + 5
            repeat(beyondTheCap) { i ->
                repository.record(
                    Fixtures.snapshot(incidentId = "incident-$i"),
                    IncidentOutcome.DISPATCHED,
                    DETECTED_AT + i,
                )
                repository.recordRejection(
                    Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.NO_FREEFALL),
                    rejectedAtEpochMillis = DETECTED_AT + i,
                )
            }

            assertEquals("every incident", beyondTheCap, db.incidents().count())
            assertEquals(RejectedCandidateEntity.RETAINED_ROWS, db.rejectedCandidates().count())
        }

    @Test
    fun `a row exactly at the retention edge is kept`() = runTest {
        repository.record(
            Fixtures.snapshot(),
            IncidentOutcome.DISPATCHED,
            detectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS,
        )

        assertEquals(0, repository.sweepRetention(NOW))
        assertEquals(1, db.incidents().count())
    }

    @Test
    fun `the 365 days apply to rejected candidates too, not only to incidents`() = runTest {
        repository.recordRejection(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.NO_FREEFALL),
            rejectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS - 1,
        )
        repository.recordRejection(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.IMPACT_TOO_WEAK),
            rejectedAtEpochMillis = NOW,
        )
        assertEquals(2, db.rejectedCandidates().count())

        assertEquals(1, repository.sweepRetention(NOW))

        assertEquals(
            listOf(SuppressionReason.IMPACT_TOO_WEAK),
            db.rejectedCandidates().newest(10).map { it.suppressionReasonOrNull() },
        )
    }

    @Test
    fun `a rejection exactly at the retention edge is kept`() = runTest {
        repository.recordRejection(
            Fixtures.verdict(isFall = false),
            rejectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS,
        )

        assertEquals(0, repository.sweepRetention(NOW))
        assertEquals(1, db.rejectedCandidates().count())
    }

    @Test
    fun `the sweep reports both tables, so a caller is never told less than it removed`() =
        runTest {
            repository.record(
                Fixtures.snapshot(incidentId = "old"),
                IncidentOutcome.DISPATCHED,
                detectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS - 1,
            )
            repository.recordRejection(
                Fixtures.verdict(isFall = false),
                rejectedAtEpochMillis = NOW - RoomIncidentRepository.RETENTION_MILLIS - 1,
            )

            assertEquals(2, repository.sweepRetention(NOW))
        }

    @Test
    fun `a trace is attached to an incident that already has a row`() = runTest {
        val snapshot = Fixtures.snapshot()
        repository.record(snapshot, IncidentOutcome.DISPATCHED, DETECTED_AT)

        assertTrue(repository.attachTrace(snapshot.incidentId, TRACE_PATH))

        assertEquals(TRACE_PATH, repository.rowFor(snapshot.incidentId)?.tracePath)
    }

    @Test
    fun `attaching touches the trace column and nothing else`() = runTest {
        val snapshot = Fixtures.snapshot()
        repository.record(snapshot, IncidentOutcome.DISPATCHED, DETECTED_AT)
        val before = requireNotNull(repository.rowFor(snapshot.incidentId))

        repository.attachTrace(snapshot.incidentId, TRACE_PATH)

        assertEquals(before.copy(tracePath = TRACE_PATH), repository.rowFor(snapshot.incidentId))
    }

    @Test
    fun `a dump that failed clears the link rather than leaving a stale one`() = runTest {
        val snapshot = Fixtures.snapshot()
        repository.record(snapshot, IncidentOutcome.DISPATCHED, DETECTED_AT)
        repository.attachTrace(snapshot.incidentId, TRACE_PATH)

        assertTrue(repository.attachTrace(snapshot.incidentId, null))

        assertNull(repository.rowFor(snapshot.incidentId)?.tracePath)
    }

    @Test
    fun `attaching to an incident with no row answers false rather than inventing one`() = runTest {
        assertFalse(repository.attachTrace("no-such-incident", TRACE_PATH))

        assertNull(repository.rowFor("no-such-incident"))
    }

    @Test
    fun `a database that cannot be opened costs the history and nothing else`() = runTest {
        val unopenable = RoomIncidentRepository(
            Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                GuardianDatabase::class.java,
            ).openHelperFactory(
                DeferredOpenHelperFactory {
                    throw IllegalStateException("could not store the generated passphrase")
                },
            ).build(),
        )

        assertFalse(unopenable.record(Fixtures.snapshot(), IncidentOutcome.COUNTING, DETECTED_AT))
        assertFalse(unopenable.recordDispatch(Fixtures.INCIDENT_ID, "FALL", 1, listOf(sent())))
        assertFalse(unopenable.recordRejection(Fixtures.verdict(isFall = false), 1_000L))
        assertFalse(unopenable.attachTrace(Fixtures.INCIDENT_ID, TRACE_PATH))
        assertFalse(
            unopenable.recordRefusal(Fixtures.snapshot(), DETECTED_AT, LIVE_INCIDENT_ID, REFUSAL_REASON),
        )
        assertNull(unopenable.rowFor(Fixtures.INCIDENT_ID))
        assertNull(unopenable.snapshotFor(Fixtures.INCIDENT_ID))
        assertNull(unopenable.newest(10))
        assertNull(unopenable.sweepRetention(NOW))
    }

    @Test
    fun `a corrupt column costs the incident rather than screen`() = runTest {
        repository.record(Fixtures.snapshot(), IncidentOutcome.DISPATCHED, DETECTED_AT)
        db.openHelper.writableDatabase.execSQL(
            "UPDATE incidents SET vitals_heart_rate_samples_after = '118,x,131'",
        )

        assertNull(repository.snapshotFor(Fixtures.INCIDENT_ID))
        assertNull(repository.rowFor(Fixtures.INCIDENT_ID))
        assertNull(repository.newest(10))
    }

    @Test
    fun `a corrupt verdict column degrades here too, and always did need to`() = runTest {
        repository.record(Fixtures.snapshot(), IncidentOutcome.DISPATCHED, DETECTED_AT)
        db.openHelper.writableDatabase.execSQL("UPDATE incidents SET verdict = '{ not json'")

        assertNull(repository.snapshotFor(Fixtures.INCIDENT_ID))
        assertNull(repository.newest(10))
    }

    @Test
    fun `one corrupt row is the whole page, and that is a bound rather than an oversight`() =
        runTest {
            listOf("incident-intact", "incident-rotted").forEach { id ->
                repository.record(Fixtures.snapshot(incidentId = id), IncidentOutcome.DISPATCHED, DETECTED_AT)
            }
            db.openHelper.writableDatabase.execSQL(
                "UPDATE incidents SET vitals_heart_rate_samples_after = '118,x' " +
                    "WHERE incident_id = 'incident-rotted'",
            )

            assertNull(repository.newest(10))
            assertEquals("incident-intact", repository.rowFor("incident-intact")?.incidentId)
        }

    @Test
    fun `a sweep that could only clear one of its two tables is not a completed sweep`() =
        runTest {
            repository.record(Fixtures.snapshot(), IncidentOutcome.DISPATCHED, DETECTED_AT)
            db.openHelper.writableDatabase.execSQL("DROP TABLE rejected_candidates")

            assertNull(
                "half a retention promise kept is not a retention promise kept",
                repository.sweepRetention(NOW + RoomIncidentRepository.RETENTION_MILLIS),
            )
        }

    @Test
    fun `a inert default is inert, and says so rather than pretending to have written`() = runTest {
        val none = IncidentRepository.None

        assertFalse(
            "a repository nobody wired must not report success",
            none.record(Fixtures.snapshot(), IncidentOutcome.COUNTING, DETECTED_AT),
        )
        assertFalse(none.recordRejection(Fixtures.verdict(isFall = false), 1_000L))
        assertFalse(none.attachTrace(Fixtures.INCIDENT_ID, TRACE_PATH))
        assertFalse(none.recordRefusal(Fixtures.snapshot(), DETECTED_AT, LIVE_INCIDENT_ID, REFUSAL_REASON))
        assertNull(none.snapshotFor(Fixtures.INCIDENT_ID))
        assertNull(none.rowFor(Fixtures.INCIDENT_ID))
        assertNull(none.newest(10))
        assertNull(none.newestWithOutcome(IncidentOutcome.REFUSED.name, 10))
    }

    private companion object {
        const val DETECTED_AT = 1_760_000_000_000L
        const val NOW = 1_800_000_000_000L

        const val TRACE_PATH = "/data/user/0/app/files/traces/1769000000000-incident_1.imut"

        const val LIVE_INCIDENT_ID = "incident-already-counting"
        const val REFUSAL_REASON = "COUNTDOWN_LIVE"

        fun sent() = DispatchAttempt(Fixtures.dispatchResult(), "SENT")

        fun failed() = DispatchAttempt(
            Fixtures.dispatchResult(
                target = Fixtures.target(id = "contact-marek", displayName = "Marek", priority = 1),
                success = false,
                detail = "no service",
            ),
            "SEND_FAILED",
        )
    }

    @Test
    fun `a database that will not open answers null, not an empty refusal list`() = runTest {
        val snapshot = Fixtures.snapshot()
        repository.recordRefusal(
            snapshot,
            DETECTED_AT,
            liveIncidentId = "fall-1",
            refusalReason = "COUNTDOWN_LIVE",
        )

        assertEquals(
            listOf(snapshot.incidentId),
            repository.newestWithOutcome(IncidentOutcome.REFUSED.name, 20)?.map { it.incidentId },
        )
        assertTrue(
            "a rejection is not a refusal",
            repository.newestWithOutcome(IncidentOutcome.DISPATCHED.name, 20)!!.isEmpty(),
        )

        db.close()

        assertNull(
            "an unreadable database is not an empty list",
            repository.newestWithOutcome(IncidentOutcome.REFUSED.name, 20),
        )
    }
}
