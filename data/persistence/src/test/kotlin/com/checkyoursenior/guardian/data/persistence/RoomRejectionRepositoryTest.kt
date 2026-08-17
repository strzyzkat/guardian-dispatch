package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.suppressionReasonOrNull
import com.checkyoursenior.guardian.data.persistence.security.DeferredOpenHelperFactory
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
class RoomRejectionRepositoryTest {
    private lateinit var db: GuardianDatabase
    private lateinit var writes: RoomIncidentRepository
    private lateinit var repository: RoomRejectionRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        writes = RoomIncidentRepository(db)
        repository = RoomRejectionRepository(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `the newest rejections come back newest first, with their reasons`() = runTest {
        writes.recordRejection(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.NO_FREEFALL),
            rejectedAtEpochMillis = 1_000L,
        )
        writes.recordRejection(
            Fixtures.verdict(isFall = false, suppressionReason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP),
            rejectedAtEpochMillis = 2_000L,
        )

        val rows = repository.newest(20)!!

        assertEquals(
            listOf(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, SuppressionReason.NO_FREEFALL),
            rows.map { it.suppressionReasonOrNull() },
        )
    }

    @Test
    fun `asking for more than there are is answered by everything there is`() = runTest {
        writes.recordRejection(Fixtures.verdict(isFall = false), rejectedAtEpochMillis = 1_000L)

        assertEquals(1, repository.newest(20)!!.size)
    }

    @Test
    fun `an engine that has rejected nothing answers with an empty list, not a failure`() = runTest {
        assertEquals(emptyList<Any>(), repository.newest(20))
    }

    @Test
    fun `a database that cannot be opened answers null, not an empty list`() = runTest {
        val unopenable = RoomRejectionRepository(
            Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                GuardianDatabase::class.java,
            ).openHelperFactory(
                DeferredOpenHelperFactory {
                    error("this phone cannot produce its database key")
                },
            ).build(),
        )

        assertNull(unopenable.newest(20))
    }

    @Test
    fun `a query SQLite refuses answers null rather than taking the process down`() = runTest {
        writes.recordRejection(Fixtures.verdict(isFall = false), rejectedAtEpochMillis = 1_000L)
        db.openHelper.writableDatabase.execSQL("DROP TABLE rejected_candidates")

        assertNull(repository.newest(20))
    }

    @Test
    fun `the inert default answers null, which is what an unwired graph should look like`() = runTest {
        assertTrue(RejectionRepository.None.newest(20) == null)
    }
}
