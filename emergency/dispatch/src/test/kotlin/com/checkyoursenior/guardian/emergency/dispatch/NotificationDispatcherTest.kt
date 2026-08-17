package com.checkyoursenior.guardian.emergency.dispatch

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDispatcherTest {
    private val notifier = RecordingAlertNotifier()
    private val messages = StubAlertMessages()
    private val subject = NotificationDispatcher(notifier, messages)

    private val ala = target("ala", displayName = "Ala")

    private fun post(kind: AlertKind = AlertKind.ALERT) = runBlocking { subject.send(incident(), ala, kind) }

    @Test
    fun `the notification carries the message the SMS would have carried`() {
        val outcome = post()

        assertEquals(listOf("ala" to "ALERT(ALERT) for Ala"), notifier.posted)
        assertTrue(outcome is DispatchOutcome.Delivered)
    }

    @Test
    fun `the result says a person was asked, not that a contact was reached`() {
        val detail = post().detail

        assertEquals("asked you to text Ala yourself", detail)
    }

    @Test
    fun `notifications switched off is a permanent failure`() {
        notifier.result = AlertNotifyResult.Failed("notifications for Guardian are switched off", retryable = false)

        val outcome = post()

        assertTrue("expected a permanent outcome, got $outcome", outcome is DispatchOutcome.Permanent)
        assertEquals(
            "we couldn't ask you to text Ala — notifications for Guardian are switched off",
            outcome.detail,
        )
    }

    @Test
    fun `a transient posting failure is retried like any other`() {
        notifier.result = AlertNotifyResult.Failed("the shade is busy", retryable = true)

        assertTrue(post() is DispatchOutcome.Retryable)
    }
}
