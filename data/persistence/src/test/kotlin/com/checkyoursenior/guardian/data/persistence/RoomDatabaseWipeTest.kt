package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.toContactEntity
import com.checkyoursenior.guardian.data.persistence.security.DeferredOpenHelperFactory
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomDatabaseWipeTest {
    private lateinit var db: GuardianDatabase

    private lateinit var subject: RoomDatabaseWipe

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        subject = RoomDatabaseWipe(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun fillEveryTable() {
        val repository = RoomIncidentRepository(db)
        repository.record(Fixtures.snapshot(), IncidentOutcome.DISPATCHED, DETECTED_AT)
        repository.recordDispatch(
            Fixtures.INCIDENT_ID,
            "FALL",
            1,
            listOf(DispatchAttempt(Fixtures.dispatchResult(), "SENT")),
        )
        repository.recordRejection(Fixtures.verdict(isFall = false), 1_000L)
        db.contacts().upsert(Fixtures.target().toContactEntity(createdAtEpochMillis = 1L))
        db.settings().save(Fixtures.settings())
    }

    private suspend fun rowsPerTable(): Map<String, Int> = mapOf(
        "incidents" to db.incidents().count(),
        "dispatch_results" to db.dispatchResults().count(),
        "rejected_candidates" to db.rejectedCandidates().count(),
        "contacts" to db.contacts().count(),
        "settings" to db.settings().count(),
    )

    @Test
    fun `every table the schema has is emptied, not the two somebody remembered`() = runTest {
        fillEveryTable()
        assertTrue(
            "the fixture must fill every table or this test cannot fail",
            rowsPerTable().values.all { it > 0 },
        )

        assertTrue(subject.wipe())

        assertEquals(rowsPerTable().mapValues { 0 }, rowsPerTable())
    }

    @Test
    fun `a wipe of a database with nothing in it has succeeded`() = runTest {
        assertTrue(subject.wipe())
    }

    @Test
    fun `a database that cannot be opened answers false, and does not claim the data is gone`() =
        runTest {
            val unopenable = RoomDatabaseWipe(
                Room.inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    GuardianDatabase::class.java,
                ).openHelperFactory(
                    DeferredOpenHelperFactory {
                        throw IllegalStateException("could not store the generated passphrase")
                    },
                ).build(),
            )

            assertFalse(unopenable.wipe())
        }

    @Test
    fun `the inert default reports that nothing was wiped, because nothing was`() = runTest {
        assertFalse(DatabaseWipe.None.wipe())
    }

    private companion object {
        const val DETECTED_AT = 1_760_000_000_000L
    }
}
