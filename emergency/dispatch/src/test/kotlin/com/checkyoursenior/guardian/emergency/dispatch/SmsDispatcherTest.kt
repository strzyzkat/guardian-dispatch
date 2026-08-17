package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsDispatcherTest {
    private val sender = RecordingSmsSender()
    private val messages = StubAlertMessages()
    private val subject = SmsDispatcher(sender, messages)

    private val ala = target("ala", channel = DispatchChannel.SMS, displayName = "Ala", address = "+15550101")

    private fun send(kind: AlertKind = AlertKind.ALERT) = runBlocking { subject.send(incident(), ala, kind) }

    @Test
    fun `the message goes to the target's own number`() {
        sender.result = SmsSendResult.Sent(segmentCount = 2)

        val outcome = send()

        assertEquals(listOf("+15550101" to "ALERT(ALERT) for Ala"), sender.sent)
        assertTrue(outcome is DispatchOutcome.Delivered)
        assertEquals("texted Ala in 2 part(s)", outcome.detail)
    }

    @Test
    fun `a declined SEND_SMS is unavailable, so the fallback can take over`() {
        sender.availability = SmsAvailability.PERMISSION_DENIED

        val outcome = send()

        val expected = DispatchOutcome.Unavailable(
            SmsDispatcher.PERMISSION_DENIED,
            DispatchReason.SMS_PERMISSION_DENIED,
        )
        assertEquals(expected, outcome)
        assertTrue("a declined permission must not reach the radio", sender.sent.isEmpty())
    }

    @Test
    fun `a device with no telephony is unavailable rather than failed`() {
        sender.availability = SmsAvailability.NO_TELEPHONY

        val outcome = send()

        assertEquals(DispatchOutcome.Unavailable(SmsDispatcher.NO_TELEPHONY, DispatchReason.NO_TELEPHONY), outcome)
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun `a transient failure is retryable`() {
        sender.result = SmsSendResult.Failed("there's no signal", retryable = true)

        val outcome = send()

        assertTrue("expected a retryable outcome, got $outcome", outcome is DispatchOutcome.Retryable)
        assertEquals("we couldn't text Ala — there's no signal", outcome.detail)
    }

    @Test
    fun `a failure that will not clear is permanent`() {
        sender.result = SmsSendResult.Failed("that phone number cannot be texted", retryable = false)

        val outcome = send()

        assertTrue("expected a permanent outcome, got $outcome", outcome is DispatchOutcome.Permanent)
    }

    @Test
    fun `a contact with no number is a permanent failure and never a fallback`() {
        val outcome = runBlocking { subject.send(incident(), target("bea", address = "  "), AlertKind.ALERT) }

        assertTrue("expected a permanent outcome, got $outcome", outcome is DispatchOutcome.Permanent)
        assertTrue(sender.sent.isEmpty())
        assertTrue("the words are not even built for a target with no number", messages.asked.isEmpty())
    }

    @Test
    fun `the failure reaches the user in plain language, not as a code`() {
        sender.result = SmsSendResult.Failed("there's no signal", retryable = true)

        val detail = send().detail

        assertTrue("expected the contact named: $detail", detail.contains("Ala"))
        assertTrue("expected no jargon: $detail", !detail.contains("code"))
    }
}
