package com.checkyoursenior.guardian

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.SavedContact
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactStoreReadsTest {
    private val ala = DispatchTarget("ala", "Ala", DispatchChannel.SMS, "+48111222333")

    private val neverAnswers = object : ContactStore by RecordingContactStore() {
        override suspend fun contacts(): List<SavedContact> = awaitCancellation()
    }

    @Test
    fun `a read that answers is not delayed by the bound`() = runTest {
        val store = RecordingContactStore().apply { rows += ala }

        val read = store.readSaved()

        assertEquals(listOf(ala), read.contacts.map { it.target })
        assertFalse("a healthy read must not report a failure", read.readFailed)
    }

    @Test
    fun `a read that never answers gives up and reports that it could not see the table`() = runTest {
        val read = async { neverAnswers.readSaved() }

        advanceTimeBy(READ_TIMEOUT_MILLIS - 1)
        runCurrent()
        assertTrue("the read gave up before its own bound", read.isActive)

        advanceTimeBy(2)
        val answer = read.await()

        assertTrue("a read that never answered must not read as an empty table", answer.readFailed)
        assertEquals(emptyList<SavedContact>(), answer.contacts)
    }

    @Test
    fun `the bound is a length somebody would actually wait`() {
        assertTrue(
            "a bound of ${READ_TIMEOUT_MILLIS}ms would tell a merely slow phone it has no contacts",
            READ_TIMEOUT_MILLIS >= 1_000L,
        )
        assertTrue(
            "a bound of ${READ_TIMEOUT_MILLIS}ms leaves Home green over a phone that would text nobody",
            READ_TIMEOUT_MILLIS <= 30_000L,
        )
    }
}
