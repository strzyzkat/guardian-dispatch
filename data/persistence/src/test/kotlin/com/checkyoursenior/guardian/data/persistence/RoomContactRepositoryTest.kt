package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity
import com.checkyoursenior.guardian.data.persistence.entity.toContactEntity
import com.checkyoursenior.guardian.data.persistence.security.DeferredOpenHelperFactory
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomContactRepositoryTest {
    private lateinit var db: GuardianDatabase

    private lateinit var repository: RoomContactRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        repository = RoomContactRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `the contacts come back in priority order, ties broken stably`() = runTest {
        db.contacts().upsertAll(
            listOf(
                Fixtures.target(id = "c-zoe", priority = 1).toContactEntity(1L),
                Fixtures.target(id = "c-bob", priority = 0).toContactEntity(1L),
                Fixtures.target(id = "c-ala", priority = 0).toContactEntity(1L),
            ),
        )

        assertEquals(listOf("c-ala", "c-bob", "c-zoe"), repository.targets().map { it.id })
    }

    @Test
    fun `a phone with nobody added answers with an empty list, which is not a failure`() =
        runTest {
            assertEquals(emptyList<Any>(), repository.targets())
        }

    @Test
    fun `a PHONE_CALL row that reached the table is dropped on the way out`() = runTest {
        db.contacts().upsert(
            ContactEntity(
                contactId = "c-call",
                displayName = "Emergency",
                channel = DispatchChannel.PHONE_CALL.name,
                address = "+15550101",
                priority = 0,
                verifiedAtEpochMillis = null,
                createdAtEpochMillis = 1L,
            ),
        )

        assertEquals(emptyList<Any>(), repository.targets())
    }

    @Test
    fun `a channel this build has never heard of is dropped rather than guessed at`() = runTest {
        db.contacts().upsert(
            ContactEntity(
                contactId = "c-future",
                displayName = "A channel from a later version",
                channel = "SATELLITE_UPLINK",
                address = "whatever this addresses",
                priority = 0,
                verifiedAtEpochMillis = null,
                createdAtEpochMillis = 1L,
            ),
        )

        assertEquals(emptyList<Any>(), repository.targets())
    }

    @Test
    fun `a database that cannot be opened throws here, and does not answer 'nobody'`() {
        val unopenable = RoomContactRepository(
            Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                GuardianDatabase::class.java,
            ).openHelperFactory(
                DeferredOpenHelperFactory {
                    throw IllegalStateException("could not store the generated passphrase")
                },
            ).build(),
        )

        assertThrows(IllegalStateException::class.java) { runTest { unopenable.targets() } }
    }

    @Test
    fun `R24 the inert default is a fault rather than a person with no contacts`() {
        assertThrows(IllegalStateException::class.java) { runTest { ContactRepository.None.targets() } }
    }
}
