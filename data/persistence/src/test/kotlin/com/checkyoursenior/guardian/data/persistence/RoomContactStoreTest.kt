package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity
import com.checkyoursenior.guardian.model.contacts.SavedContact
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
class RoomContactStoreTest {
    private lateinit var db: GuardianDatabase

    private lateinit var store: RoomContactStore

    private lateinit var dispatchView: RoomContactRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        store = RoomContactStore(db, WallClock { CREATED_AT })
        dispatchView = RoomContactRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a fresh install has nobody, which is the state the onboarding screen exists for`() = runTest {
        assertEquals(emptyList<SavedContact>(), store.contacts())
    }

    @Test
    fun `somebody added is somebody the alert path can see`() = runTest {
        store.add(ala())

        assertEquals(listOf("ala"), dispatchView.targets().map { it.id })
    }

    @Test
    fun `the order people were added is the order they are told in`() = runTest {
        store.add(ala())
        store.add(basia())
        store.add(celina())

        assertEquals(listOf("ala", "basia", "celina"), store.contacts().map { it.target.id })
    }

    @Test
    fun `a priority passed in is ignored rather than filed under`() = runTest {
        store.add(ala().copy(priority = 99))
        store.add(basia().copy(priority = 0))

        assertEquals(listOf("ala", "basia"), store.contacts().map { it.target.id })
    }

    @Test
    fun `adding the same id again corrects the row rather than appending a second`() = runTest {
        store.add(ala())

        store.add(ala().copy(displayName = "Ala Kowalska"))

        assertEquals(listOf("Ala Kowalska"), store.contacts().map { it.target.displayName })
    }

    @Test
    fun `correcting somebody does not move them down the list`() = runTest {
        store.add(ala())
        store.add(basia())

        store.add(ala().copy(displayName = "Ala Kowalska"))

        assertEquals(listOf("ala", "basia"), store.contacts().map { it.target.id })
    }

    @Test
    fun `removing somebody removes them from the alert path too`() = runTest {
        store.add(ala())
        store.add(basia())

        assertTrue(store.remove("ala"))

        assertEquals(listOf("basia"), dispatchView.targets().map { it.id })
    }

    @Test
    fun `removing somebody who is not there is not an error`() = runTest {
        assertFalse(store.remove("nobody"))
    }

    @Test
    fun `reorder is the order they are told in`() = runTest {
        store.add(ala())
        store.add(basia())
        store.add(celina())

        store.reorder(listOf("celina", "ala", "basia"))

        assertEquals(listOf("celina", "ala", "basia"), dispatchView.targets().map { it.id })
    }

    @Test
    fun `a reorder that does not mention somebody keeps them, after the ones it does`() = runTest {
        store.add(ala())
        store.add(basia())
        store.add(celina())

        store.reorder(listOf("celina"))

        assertEquals(listOf("celina", "ala", "basia"), store.contacts().map { it.target.id })
    }

    @Test
    fun `a reorder naming somebody who is gone ignores them rather than resurrecting them`() = runTest {
        store.add(ala())
        store.add(basia())

        store.reorder(listOf("basia", "deleted-elsewhere", "ala"))

        assertEquals(listOf("basia", "ala"), store.contacts().map { it.target.id })
    }

    @Test
    fun `somebody just added has not been verified`() = runTest {
        store.add(ala())

        assertEquals(listOf<Long?>(null), store.contacts().map { it.verifiedAtEpochMillis })
    }

    @Test
    fun `a verified contact records when, and only that contact`() = runTest {
        store.add(ala())
        store.add(basia())

        assertTrue(store.markVerified("ala", VERIFIED_AT))

        assertEquals(listOf(VERIFIED_AT, null), store.contacts().map { it.verifiedAtEpochMillis })
    }

    @Test
    fun `verifying somebody who is not there is not an error`() = runTest {
        assertFalse(store.markVerified("nobody", VERIFIED_AT))
    }

    @Test
    fun `correcting a contact's name keeps their verification`() = runTest {
        store.add(ala())
        store.markVerified("ala", VERIFIED_AT)

        store.add(ala().copy(displayName = "Ala Kowalska"))

        assertEquals(listOf(VERIFIED_AT), store.contacts().map { it.verifiedAtEpochMillis })
    }

    @Test
    fun `a new number is a new contact, and it has not been verified`() = runTest {
        store.add(ala())
        store.markVerified("ala", VERIFIED_AT)

        store.add(ala().copy(id = "ala-new-phone", address = "+48999888777"))

        assertEquals(listOf(VERIFIED_AT, null), store.contacts().map { it.verifiedAtEpochMillis })
    }

    @Test
    fun `a PHONE_CALL contact cannot be stored`() = runTest {
        val thrown = runCatching { store.add(ala().copy(channel = DispatchChannel.PHONE_CALL)) }.exceptionOrNull()

        assertTrue("must refuse the channel, but the store threw $thrown", thrown is IllegalArgumentException)
        assertEquals("and nothing may be left behind", emptyList<SavedContact>(), store.contacts())
    }

    @Test
    fun `a row the alert path would drop is not shown as a contact either`() = runTest {
        store.add(ala())
        db.contacts().upsert(
            ContactEntity(
                contactId = "smuggled",
                displayName = "Smuggled",
                channel = DispatchChannel.PHONE_CALL.name,
                address = "+48111000111",
                priority = 9,
                verifiedAtEpochMillis = null,
                createdAtEpochMillis = CREATED_AT,
            ),
        )

        assertEquals(listOf("ala"), store.contacts().map { it.target.id })
        assertEquals("and the alert path agrees", listOf("ala"), dispatchView.targets().map { it.id })
    }

    @Test
    fun `a contact with no address cannot be stored either`() = runTest {
        val thrown = runCatching { store.add(ala().copy(address = " ")) }.exceptionOrNull()

        assertTrue(
            "a blank address can only ever fail to be reached, but the store threw $thrown",
            thrown is IllegalArgumentException,
        )
        assertEquals(emptyList<SavedContact>(), store.contacts())
    }

    private fun ala() = DispatchTarget("ala", "Ala", DispatchChannel.SMS, "+48111222333")

    private fun basia() = DispatchTarget("basia", "Basia", DispatchChannel.SMS, "+48222333444")

    private fun celina() = DispatchTarget("celina", "Celina", DispatchChannel.SMS, "+48333444555")

    private companion object {
        const val CREATED_AT = 1_753_705_920_000L

        const val VERIFIED_AT = 1_753_709_520_000L
    }
}
