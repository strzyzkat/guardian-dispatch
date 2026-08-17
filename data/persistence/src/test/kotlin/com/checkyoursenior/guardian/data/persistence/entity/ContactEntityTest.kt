package com.checkyoursenior.guardian.data.persistence.entity

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.guardian.data.persistence.Fixtures
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContactEntityTest {
    private lateinit var db: GuardianDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a contact round-trips through the row it is stored as`() = runTest {
        val target = Fixtures.target()

        db.contacts().upsert(target.toContactEntity(createdAtEpochMillis = 1_000L))

        val row = requireNotNull(db.contacts().byId(target.id))
        assertEquals(1_000L, row.createdAtEpochMillis)
        assertNull("a new contact is not verified", row.verifiedAtEpochMillis)
        assertEquals(target, row.toDispatchTarget())
    }

    @Test
    fun `a phone-call contact cannot be stored`() {
        val call = Fixtures.target(channel = DispatchChannel.PHONE_CALL, address = "+48123456789")

        val thrown = assertThrows(IllegalArgumentException::class.java) {
            call.toContactEntity(createdAtEpochMillis = 1L)
        }

        assertTrue(thrown.message.orEmpty().contains("never places an automated call"))
    }

    @Test
    fun `a phone-call row already in the table is never handed back as a target`() = runTest {
        db.contacts().upsert(
            ContactEntity(
                contactId = "smuggled",
                displayName = "Somebody's landline",
                channel = DispatchChannel.PHONE_CALL.name,
                address = "+48221234567",
                priority = 0,
                verifiedAtEpochMillis = null,
                createdAtEpochMillis = 1L,
            ),
        )

        assertNull(requireNotNull(db.contacts().byId("smuggled")).toDispatchTarget())
    }

    @Test
    fun `a contact with no address is refused, and so is the local alarm`() {
        assertThrows(IllegalArgumentException::class.java) {
            Fixtures.target(address = "").toContactEntity(1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Fixtures.target(
                id = "local-alarm",
                displayName = "this phone",
                channel = DispatchChannel.LOCAL_ALARM,
                address = "",
            ).toContactEntity(1L)
        }
    }

    @Test
    fun `contacts are read in priority order with a stable tie-break`() = runTest {
        db.contacts().upsertAll(
            listOf(
                Fixtures.target(id = "c-zoe", priority = 1).toContactEntity(1L),
                Fixtures.target(id = "c-bob", priority = 0).toContactEntity(1L),
                Fixtures.target(id = "c-ala", priority = 0).toContactEntity(1L),
            ),
        )

        assertEquals(
            listOf("c-ala", "c-bob", "c-zoe"),
            db.contacts().all().map { it.contactId },
        )
    }

    @Test
    fun `verification is recorded as when, not as whether`() = runTest {
        val target = Fixtures.target()
        db.contacts().upsert(target.toContactEntity(1L))

        assertEquals(1, db.contacts().markVerified(target.id, atEpochMillis = 99_000L))

        assertEquals(99_000L, requireNotNull(db.contacts().byId(target.id)).verifiedAtEpochMillis)
    }

    @Test
    fun `a contact whose channel this build does not know is not dispatched to`() = runTest {
        db.contacts().upsert(
            ContactEntity(
                contactId = "future",
                displayName = "Future",
                channel = "SATELLITE_UPLINK",
                address = "somewhere",
                priority = 0,
                verifiedAtEpochMillis = null,
                createdAtEpochMillis = 1L,
            ),
        )

        assertNull(requireNotNull(db.contacts().byId("future")).toDispatchTarget())
    }

    @Test
    fun `a contact can be deleted by id`() = runTest {
        db.contacts().upsert(Fixtures.target().toContactEntity(1L))

        assertEquals(1, db.contacts().deleteById(Fixtures.target().id))

        assertEquals(0, db.contacts().count())
    }
}
