package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.emergency.dispatch.SmsAvailability
import com.checkyoursenior.guardian.emergency.dispatch.SmsSendResult
import com.checkyoursenior.guardian.emergency.dispatch.SmsSender
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class GuardianContactVerificationTest {
    private val sender = RecordingSmsSender()
    private val contacts = RecordingContactStore()

    private val subject = GuardianContactVerification(
        sender = sender,
        contacts = contacts,
        wallClock = WallClock { VERIFIED_AT },
        message = { TEST_MESSAGE },
    )

    @Test
    fun `a sent message verifies the contact, at the moment it was sent`() = runTest {
        contacts.rows += ala()

        assertEquals(VerificationOutcome.SENT, subject.sendTestMessage(SavedContact(ala())))

        assertEquals(listOf("ala" to VERIFIED_AT), contacts.verifications)
    }

    @Test
    fun `the message goes to that contact's own number, and says it is a test`() = runTest {
        contacts.rows += ala()

        subject.sendTestMessage(SavedContact(ala()))

        assertEquals(listOf("+48111222333" to TEST_MESSAGE), sender.sent)
    }

    @Test
    fun `a refused send verifies nobody`() = runTest {
        contacts.rows += ala()
        sender.result = SmsSendResult.Failed("no signal", retryable = true)

        assertEquals(VerificationOutcome.FAILED, subject.sendTestMessage(SavedContact(ala())))

        assertEquals(emptyList<Pair<String, Long>>(), contacts.verifications)
    }

    @Test
    fun `a declined SMS permission is reported as itself, and sends nothing`() = runTest {
        sender.availability = SmsAvailability.PERMISSION_DENIED

        assertEquals(VerificationOutcome.NO_PERMISSION, subject.sendTestMessage(SavedContact(ala())))

        assertEquals(emptyList<Pair<String, String>>(), sender.sent)
        assertEquals(emptyList<Pair<String, Long>>(), contacts.verifications)
    }

    @Test
    fun `a phone with no telephony is reported as itself, and sends nothing`() = runTest {
        sender.availability = SmsAvailability.NO_TELEPHONY

        assertEquals(VerificationOutcome.NO_TELEPHONY, subject.sendTestMessage(SavedContact(ala())))

        assertEquals(emptyList<Pair<String, String>>(), sender.sent)
    }

    @Test
    fun `a message that went is reported as sent even if the row could not be written`() = runTest {
        assertEquals(VerificationOutcome.SENT, subject.sendTestMessage(SavedContact(ala())))

        assertEquals(listOf("+48111222333" to TEST_MESSAGE), sender.sent)
    }

    @Test
    fun `R20 a message that went is reported as sent even if the write threw`() = runTest {
        contacts.rows += ala()
        contacts.failsToOpen = true

        assertEquals(VerificationOutcome.SENT, subject.sendTestMessage(SavedContact(ala())))

        assertEquals("the message must not be sent twice", listOf("+48111222333" to TEST_MESSAGE), sender.sent)
    }

    private fun ala() = DispatchTarget("ala", "Ala", DispatchChannel.SMS, "+48111222333")

    private class RecordingSmsSender : SmsSender {
        var availability = SmsAvailability.AVAILABLE
        var result: SmsSendResult = SmsSendResult.Sent(segmentCount = 1)
        val sent = mutableListOf<Pair<String, String>>()

        override fun availability(): SmsAvailability = availability

        override suspend fun send(address: String, message: String): SmsSendResult {
            sent += address to message
            return result
        }
    }

    private class RecordingContactStore : ContactStore {
        val rows = mutableListOf<DispatchTarget>()
        val verifications = mutableListOf<Pair<String, Long>>()

        var failsToOpen = false

        override suspend fun contacts(): List<SavedContact> = rows.map { SavedContact(it) }

        override suspend fun add(target: DispatchTarget) {
            rows += target
        }

        override suspend fun remove(contactId: String): Boolean = rows.removeAll { it.id == contactId }

        override suspend fun reorder(contactIds: List<String>) = Unit

        override suspend fun markVerified(contactId: String, atEpochMillis: Long): Boolean {
            check(!failsToOpen) { "the device cannot produce the key this database is encrypted with" }
            if (rows.none { it.id == contactId }) return false
            verifications += contactId to atEpochMillis
            return true
        }
    }

    private companion object {
        const val VERIFIED_AT = 1_753_705_920_000L
        const val TEST_MESSAGE = "This is only a test from Guardian."
    }
}
