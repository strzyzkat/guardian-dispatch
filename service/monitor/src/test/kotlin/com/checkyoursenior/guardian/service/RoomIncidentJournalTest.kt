package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.entity.DispatchResultEntity
import com.checkyoursenior.guardian.data.persistence.entity.GeoFixRecord
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.toEntity
import com.checkyoursenior.guardian.data.persistence.entity.toRecord
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.toRecord
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomIncidentJournalTest {
    private val repository = ScriptedRepository()
    private val journal = RoomIncidentJournal(repository)

    @Test
    fun `the list is what the database holds, newest first as the query returns it`() = runBlocking {
        repository.rows = listOf(incident("incident-1"), incident("incident-2"))

        val page = journal.newest(20)

        assertEquals(listOf("incident-1", "incident-2"), page.incidents.map { it.incidentId })
        assertEquals(IncidentOutcome.DISPATCHED, page.incidents.first().outcome)
        assertFalse(page.unavailable)
        assertEquals(0, page.unreadableRows)
    }

    @Test
    fun `an outcome this build does not know keeps its row off the screen`() = runBlocking {
        repository.rows = listOf(incident("incident-1", outcome = "ESCALATED_TO_CARER"), incident("incident-2"))

        assertEquals(listOf("incident-2"), journal.newest(20).incidents.map { it.incidentId })
    }

    @Test
    fun `R16 a row this build cannot describe is counted rather than silently dropped`() = runBlocking {
        repository.rows = listOf(
            incident("incident-1", outcome = "ESCALATED_TO_CARER"),
            incident("incident-2", outcome = "ESCALATED_TO_CARER"),
            incident("incident-3"),
        )

        val page = journal.newest(20)

        assertEquals(listOf("incident-3"), page.incidents.map { it.incidentId })
        assertEquals(2, page.unreadableRows)
        assertFalse(page.unavailable)
    }

    @Test
    fun `R16 a read that failed is unavailable rather than an empty history`() = runBlocking {
        repository.rows = null

        val page = journal.newest(20)

        assertTrue(page.unavailable)
        assertTrue(page.incidents.isEmpty())
        assertNull(journal.detail("incident-1"))
    }

    @Test
    fun `a database with nothing in it is empty and available, which is not the same answer`() =
        runBlocking {
            repository.rows = emptyList()

            val page = journal.newest(20)

            assertFalse(page.unavailable)
            assertTrue(page.incidents.isEmpty())
        }

    @Test
    fun `R16 the inert journal reports that it has not looked, rather than that nothing happened`() =
        runBlocking {
            val page = IncidentJournal.None.newest(20)

            assertTrue(page.unavailable)
            assertTrue(page.incidents.isEmpty())
            assertNull(IncidentJournal.None.detail("incident-1"))
        }

    @Test
    fun `the detail carries every attempt, in the order they were made`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))
        repository.attempts = listOf(
            attempt("Ala", success = false, reason = "SEND_FAILED", attemptNumber = 1),
            attempt("Ala", success = true, reason = "SENT", attemptNumber = 2),
        )

        val detail = journal.detail("incident-1")!!

        assertEquals(2, detail.attempts.size)
        assertEquals(listOf(1, 2), detail.attempts.map { it.attemptNumber })
        assertEquals(
            "a contact reached only on the second try is two facts, not one",
            listOf(false, true),
            detail.attempts.map { it.succeeded },
        )
    }

    @Test
    fun `R16 attempts that could not be read are not reported as nobody having been told`() =
        runBlocking {
            repository.rows = listOf(incident("incident-1"))
            repository.attempts = null

            val detail = journal.detail("incident-1")!!

            assertTrue(detail.attemptsUnavailable)
            assertTrue(detail.attempts.isEmpty())
        }

    @Test
    fun `an incident that really told nobody is available and empty, which is a different fact`() =
        runBlocking {
            repository.rows = listOf(incident("incident-1"))
            repository.attempts = emptyList()

            val detail = journal.detail("incident-1")!!

            assertFalse(detail.attemptsUnavailable)
            assertTrue(detail.attempts.isEmpty())
        }

    @Test
    fun `a stored reason becomes the code the screen can localise`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))
        repository.attempts = listOf(attempt("Ala", success = false, reason = "RATE_LIMITED"))

        assertEquals(DispatchReason.RATE_LIMITED, journal.detail("incident-1")!!.attempts.single().reason)
    }

    @Test
    fun `a reason this build does not know is not guessed at`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))
        repository.attempts = listOf(attempt("Ala", success = false, reason = "ESCALATED_TO_CARER"))

        assertEquals(DispatchReason.UNKNOWN, journal.detail("incident-1")!!.attempts.single().reason)
    }

    @Test
    fun `a row written before the reason column reads as unknown`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))
        repository.attempts = listOf(attempt("Ala", success = true, reason = DispatchResultEntity.UNKNOWN_REASON))

        assertEquals(DispatchReason.UNKNOWN, journal.detail("incident-1")!!.attempts.single().reason)
    }

    @Test
    fun `an incident nobody has heard of has no detail`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))

        assertNull(journal.detail("incident-9"))
    }

    @Test
    fun `a verdict with nothing measured on it explains nothing`() = runBlocking {
        repository.rows = listOf(incident("incident-1"))

        val story = journal.detail("incident-1")!!.story

        assertTrue("expected silence, got $story", story.isEmpty())
    }

    @Test
    fun `the detail explains the fall in facts, not in the log line`() = runBlocking {
        repository.rows = listOf(incident("incident-1", features = measuredFeatures()))

        val story = journal.detail("incident-1")!!.story

        assertEquals(FallFactKind.entries, story.map { it.kind })
        assertEquals(4.2f, story.first { it.kind == FallFactKind.LANDED_HARD }.value)
    }

    @Test
    fun `the detail carries where they were, for the map`() = runBlocking {
        repository.rows = listOf(incident("incident-1", location = FIX.toRecord()))

        assertEquals(FIX, journal.detail("incident-1")!!.location)
        assertTrue(journal.newest(20).incidents.single().hadLocation)
    }

    @Test
    fun `a half-written location is absent from the list and from the detail alike`() = runBlocking {
        val half = FIX.toRecord().copy(longitude = null)
        repository.rows = listOf(incident("incident-1", location = half))

        assertNull(journal.detail("incident-1")!!.location)
        assertFalse(
            "the list must not promise what the detail cannot show",
            journal.newest(20).incidents.single().hadLocation,
        )
    }

    private fun incident(
        id: String,
        outcome: String = IncidentOutcome.DISPATCHED.name,
        location: GeoFixRecord? = null,
        features: FeatureVector = FeatureVectors.unmeasurable(),
    ) = IncidentEntity(
        incidentId = id,
        outcome = outcome,
        detectedAtEpochMillis = DETECTED_AT,
        impactEpochMillis = DETECTED_AT,
        verdict = verdict(isFall = true).copy(features = features).toRecord(),
        location = location,
        vitals = VitalsSnapshot(available = false).toRecord(),
        batteryPercent = 50,
        deviceProfileId = "profile",
        tracePath = null,
    )

    private fun attempt(
        name: String,
        success: Boolean,
        reason: String,
        attemptNumber: Int = 1,
    ): DispatchResultEntity = DispatchResult(
        target = DispatchTarget("contact-$name", name, DispatchChannel.SMS, "+4811122233"),
        success = success,
        detail = "diagnostic English",
        attemptedAtEpochMillis = DETECTED_AT,
    ).toEntity("incident-1", "ALERT", attemptNumber, reason)

    private class ScriptedRepository : IncidentRepository by IncidentRepository.None {
        var rows: List<IncidentEntity>? = emptyList()

        var attempts: List<DispatchResultEntity>? = emptyList()

        override suspend fun newest(limit: Int): List<IncidentEntity>? = rows?.take(limit)

        override suspend fun rowFor(incidentId: String): IncidentEntity? =
            rows?.firstOrNull { it.incidentId == incidentId }

        override suspend fun attemptsFor(incidentId: String): List<DispatchResultEntity>? = attempts
    }

    private fun measuredFeatures() = FeatureVectors.unmeasurable().copy(
        freefallMinG = 0.41f,
        freefallDurationNanos = 310_000_000L,
        impactPeakG = 4.2f,
        postureChangeDeg = 81f,
        altitudeDropM = 1.12f,
        immobilityRatio = 0.93f,
        preFallGaitDetected = true,
        fallConfidence = 0.71f,
        dropConfidence = 0.22f,
    )

    private companion object {
        const val DETECTED_AT = 1_753_705_920_000L

        val FIX = GeoFix(
            latitude = 52.2297,
            longitude = 21.0122,
            accuracyMetres = 12f,
            epochMillis = DETECTED_AT,
            provider = "fused",
        )
    }
}
