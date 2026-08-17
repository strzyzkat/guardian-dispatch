package com.checkyoursenior.guardian.data.persistence.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.data.persistence.Fixtures
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.toContactEntity
import com.checkyoursenior.guardian.data.persistence.entity.toEntity
import com.checkyoursenior.guardian.data.persistence.entity.toRejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.toSnapshot
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GuardianDatabaseTest {
    private lateinit var db: GuardianDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `an incident round-trips through the row it is stored as`() = runTest {
        val snapshot = Fixtures.snapshot()

        db.incidents().upsert(
            snapshot.toEntity(
                outcome = IncidentOutcome.DISPATCHED,
                detectedAtEpochMillis = Fixtures.DETECTED_AT_EPOCH_MILLIS,
            ),
        )

        val row = requireNotNull(db.incidents().byId(Fixtures.INCIDENT_ID))
        assertEquals(IncidentOutcome.DISPATCHED.name, row.outcome)
        assertEquals(Fixtures.DETECTED_AT_EPOCH_MILLIS, row.detectedAtEpochMillis)
        assertEquals(snapshot, row.toSnapshot())
    }

    @Test
    fun `a verdict whose features are all sentinels survives the column`() = runTest {
        val unmeasurable = Fixtures.verdict(features = Fixtures.features())
        val snapshot = Fixtures.snapshot(verdict = unmeasurable)

        db.incidents().upsert(snapshot.toEntity(IncidentOutcome.DISPATCHED, 1L))
        val read = requireNotNull(db.incidents().byId(Fixtures.INCIDENT_ID)).toSnapshot()

        assertTrue("fallConfidence", read.verdict.features.fallConfidence.isNaN())
        assertEquals(-1, read.verdict.features.saturatedSampleCount)
        assertEquals(-1L, read.verdict.features.impactPulseWidthNanos)
        assertEquals(
            unmeasurable.features.freefallMinG.toRawBits(),
            read.verdict.features.freefallMinG.toRawBits(),
        )
    }

    @Test
    fun `an incident with no location at all is stored and read back as having none`() = runTest {
        val snapshot = Fixtures.snapshot(location = null)

        db.incidents().upsert(snapshot.toEntity(IncidentOutcome.DISPATCHED, 1L))

        assertNull(requireNotNull(db.incidents().byId(Fixtures.INCIDENT_ID)).toSnapshot().location)
    }

    @Test
    fun `an incident whose vitals were unavailable keeps the reason`() = runTest {
        val snapshot = Fixtures.snapshot(
            vitals = Fixtures.vitals(
                available = false,
                heartRateBpmBefore = null,
                heartRateBpmAfter = null,
                heartRateSamplesAfter = emptyList(),
                stepsInPriorHour = null,
                unavailableReason = "Health Connect is not installed",
            ),
        )

        db.incidents().upsert(snapshot.toEntity(IncidentOutcome.DISPATCHED, 1L))
        val vitals = requireNotNull(db.incidents().byId(Fixtures.INCIDENT_ID)).toSnapshot().vitals

        assertEquals(false, vitals.available)
        assertEquals("Health Connect is not installed", vitals.unavailableReason)
        assertEquals(emptyList<Int>(), vitals.heartRateSamplesAfter)
    }

    @Test
    fun `the history reads newest first and filters by outcome`() = runTest {
        val dao = db.incidents()
        dao.upsert(
            Fixtures.snapshot(incidentId = "old").toEntity(IncidentOutcome.CANCELLED, 1_000L),
        )
        dao.upsert(
            Fixtures.snapshot(incidentId = "new").toEntity(IncidentOutcome.DISPATCHED, 3_000L),
        )
        dao.upsert(
            Fixtures.snapshot(incidentId = "middle").toEntity(IncidentOutcome.DISPATCHED, 2_000L),
        )

        assertEquals(listOf("new", "middle", "old"), dao.newest(limit = 10).map { it.incidentId })
        assertEquals(
            listOf("new", "middle"),
            dao.newestWithOutcome(IncidentOutcome.DISPATCHED.name, limit = 10).map { it.incidentId },
        )
    }

    @Test
    fun `deleting an incident cascades into its dispatch results`() = runTest {
        db.incidents().upsert(Fixtures.snapshot().toEntity(IncidentOutcome.DISPATCHED, 1L))
        db.dispatchResults().insert(
            Fixtures.dispatchResult().toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 1),
        )
        assertEquals(1, db.dispatchResults().count())

        assertEquals(1, db.incidents().deleteOlderThan(beforeEpochMillis = 2L))

        assertEquals(0, db.dispatchResults().count())
    }

    @Test
    fun `dispatch results are read in the order they were attempted`() = runTest {
        val first = Fixtures.dispatchResult(
            success = false,
            detail = "no service [attempt 1]",
            attemptedAtEpochMillis = 100L,
        )
        val retry = Fixtures.dispatchResult(
            success = true,
            detail = "sent [attempt 2]",
            attemptedAtEpochMillis = 2_100L,
        )
        db.incidents().upsert(Fixtures.snapshot().toEntity(IncidentOutcome.DISPATCHED, 1L))
        db.dispatchResults().insertAll(
            listOf(
                retry.toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 2),
                first.toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 1),
            ),
        )

        val read = db.dispatchResults().forIncident(Fixtures.INCIDENT_ID)

        assertEquals(listOf(1, 2), read.map { it.attemptNumber })
        assertEquals(listOf(false, true), read.map { it.success })
    }

    @Test
    fun `the rejected-candidate list keeps the newest twenty and no more`() = runTest {
        val dao = db.rejectedCandidates()
        val suppressed = Fixtures.verdict(
            isFall = false,
            suppressionReason = SuppressionReason.LOW_CONFIDENCE,
        )
        val timestamps = List(3) { 0L } + List(10) { 1L } + List(12) { 2L }
        timestamps.forEach { at ->
            dao.insert(suppressed.toRejectedCandidateEntity(rejectedAtEpochMillis = at))
        }
        assertEquals(25, dao.count())

        assertEquals(5, dao.trimToNewest(RejectedCandidateEntity.RETAINED_ROWS))

        assertEquals(RejectedCandidateEntity.RETAINED_ROWS, dao.count())
        assertEquals((25L downTo 6L).toList(), dao.newest(limit = 50).map { it.id })
    }

    @Test
    fun `a rejection keeps the reason as a column and inside the verdict`() = runTest {
        val dao = db.rejectedCandidates()
        val drop = Fixtures.verdict(
            isFall = false,
            suppressionReason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP,
        )

        dao.insert(drop.toRejectedCandidateEntity(rejectedAtEpochMillis = 7L, tracePath = "t/1.imut"))

        val row = dao.newestWithReason(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP.name, 10).single()
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP.name, row.suppressionReason)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, row.verdict.toVerdictReason())
        assertEquals("t/1.imut", row.tracePath)
    }

    @Test
    fun `delete-all empties every table, each of which is populated first`() = runTest {
        db.incidents().upsert(Fixtures.snapshot().toEntity(IncidentOutcome.DISPATCHED, 1L))
        db.dispatchResults().insert(
            Fixtures.dispatchResult().toEntity(Fixtures.INCIDENT_ID, "ALERT", 1),
        )
        db.rejectedCandidates().insert(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.LOW_CONFIDENCE)
                .toRejectedCandidateEntity(rejectedAtEpochMillis = 1L),
        )
        db.contacts().upsert(Fixtures.target().toContactEntity(createdAtEpochMillis = 1L))
        db.settings().save(Fixtures.settings())
        assertEquals(1, db.incidents().count())
        assertEquals(1, db.dispatchResults().count())
        assertEquals(1, db.rejectedCandidates().count())
        assertEquals(1, db.contacts().count())
        assertEquals(1, db.settings().count())

        db.incidents().deleteAll()
        db.rejectedCandidates().deleteAll()
        db.contacts().deleteAll()
        db.settings().deleteAll()

        assertEquals(0, db.incidents().count())
        assertEquals("dispatch rows go with their incident", 0, db.dispatchResults().count())
        assertEquals(0, db.rejectedCandidates().count())
        assertEquals("third parties' numbers", 0, db.contacts().count())
        assertEquals(0, db.settings().count())
    }
}

private fun com.checkyoursenior.guardian.model.incident.VerdictRecord.toVerdictReason(): SuppressionReason? =
    SuppressionReason.entries.firstOrNull { it.name == suppressionReason }
