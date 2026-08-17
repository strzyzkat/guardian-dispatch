package com.checkyoursenior.guardian.emergency.dispatch

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidAlertNotifierTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shadow get() = shadowOf(manager)

    private val subject = AndroidAlertNotifier(context)

    private val ala = target("ala", displayName = "Ala", address = "+15550101")

    private fun post(message: String = "GUARDIAN ALERT: text me") = subject.notifyToSend(ala, message)

    @Test
    fun `the fallback posts a notification for the contact`() {
        val result = post()

        assertEquals(AlertNotifyResult.Posted, result)
        assertEquals(1, shadow.size())
    }

    @Test
    fun `the pending intent opens an SMS composer and never a dialler`() {
        post("GUARDIAN ALERT: text me")

        val intent = composerIntent()
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals(
            "smsto, never tel — nothing here may place or prepare a call",
            "smsto",
            intent.data?.scheme,
        )
        assertEquals("+15550101", intent.data?.schemeSpecificPart)
    }

    @Test
    fun `the message is already typed, so the user's job is one tap`() {
        post("GUARDIAN ALERT: text me")

        assertEquals("GUARDIAN ALERT: text me", composerIntent().getStringExtra(AndroidAlertNotifier.EXTRA_SMS_BODY))
    }

    @Test
    fun `each contact gets its own notification rather than overwriting the last`() {
        subject.notifyToSend(ala, "for Ala")
        subject.notifyToSend(target("bea", displayName = "Bea", address = "+15550102"), "for Bea")

        assertEquals("three contacts must not collapse into one prompt", 2, shadow.size())
    }

    @Test
    fun `notifications switched off is a recorded failure, not a silence`() {
        shadow.setNotificationsEnabled(false)

        val result = post()

        assertTrue("expected a failure, got $result", result is AlertNotifyResult.Failed)
        assertFalse("a setting will not change in two seconds", (result as AlertNotifyResult.Failed).retryable)
        assertEquals(0, shadow.size())
    }

    @Test
    fun `the channel is created at IMPORTANCE_HIGH and is not the monitoring notice`() {
        post()

        val channel = requireNotNull(manager.notificationChannels.singleOrNull()) {
            "expected exactly one channel, got ${manager.notificationChannels}"
        }
        assertEquals(AndroidAlertNotifier.CHANNEL_DISPATCH, channel.id)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertNotNull(channel.description)
    }

    @Test
    fun `the notification names the contact so three prompts are legible`() {
        post()

        val posted = shadow.allNotifications.single()
        assertEquals("Tap to text Ala", posted.extras.getString(android.app.Notification.EXTRA_TITLE))
    }

    private fun composerIntent(): Intent {
        val posted = shadow.allNotifications.last()
        val pending = requireNotNull(posted.contentIntent) { "the notification carries no content intent" }
        return shadowOf(pending).savedIntent
    }
}
