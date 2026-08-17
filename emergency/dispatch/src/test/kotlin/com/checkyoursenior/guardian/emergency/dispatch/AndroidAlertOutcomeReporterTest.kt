package com.checkyoursenior.guardian.emergency.dispatch

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidAlertOutcomeReporterTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shadow get() = shadowOf(manager)

    private val subject = AndroidAlertOutcomeReporter(context)

    private fun report(contactsTried: Int = 2, localAlarmSounded: Boolean = true) =
        subject.onContactsNotReached(UndeliveredAlert("i-1", contactsTried, localAlarmSounded))

    private fun posted(): Notification =
        requireNotNull(shadow.getNotification(AndroidAlertOutcomeReporter.NOTIFICATION_ID))

    private fun textOf(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun titleOf(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun retraction(contactsStillBelieving: Int = 2) =
        subject.onRetractionNotReached(UndeliveredRetraction("i-1", contactsStillBelieving))

    private fun postedRetraction(): Notification =
        requireNotNull(shadow.getNotification(AndroidAlertOutcomeReporter.RETRACTION_NOTIFICATION_ID))

    @Test
    fun `an undelivered retraction posts its own notification beside the alert's`() {
        report()
        retraction()

        assertEquals(2, shadow.size())
        assertNotNull(postedRetraction())
    }

    @Test
    fun `the retraction notice says how many people still believe it, and what to do`() {
        retraction(contactsStillBelieving = 3)

        assertTrue(titleOf(postedRetraction()), titleOf(postedRetraction()).contains("3"))
        val body = textOf(postedRetraction())
        assertTrue(body, body.contains("call them"))
        assertFalse("user copy must not say 'failed': $body", body.contains("failed"))
    }

    @Test
    fun `an undelivered alert posts a notification`() {
        report()

        assertEquals(1, shadow.size())
        assertNotNull(posted())
    }

    @Test
    fun `the title says how many contacts were tried`() {
        report(contactsTried = 3)

        assertTrue(titleOf(posted()), titleOf(posted()).contains("3"))
    }

    @Test
    fun `one contact gets the singular sentence and no number`() {
        report(contactsTried = 1)

        val title = titleOf(posted())
        assertFalse(title, title.contains("1"))
    }

    @Test
    fun `a sounding alarm and a silent phone are told apart`() {
        report(localAlarmSounded = true)
        val sounding = textOf(posted())

        report(localAlarmSounded = false)
        val silent = textOf(posted())

        assertTrue(sounding, sounding.contains("alarm is sounding"))
        assertTrue(silent, silent.contains("could not sound"))
        assertFalse(silent == sounding)
    }

    @Test
    fun `a second undelivered alert does not stack`() {
        report()
        subject.onContactsNotReached(UndeliveredAlert("i-2", 2, localAlarmSounded = true))

        assertEquals(1, shadow.size())
    }

    @Test
    fun `notifications being switched off is recorded rather than thrown`() {
        shadow.setNotificationsEnabled(false)

        report()

        assertEquals(0, shadow.size())
        assertEquals("notifications for Guardian are switched off", subject.lastFailure)
    }

    @Test
    fun `a posted notification clears an earlier failure`() {
        shadow.setNotificationsEnabled(false)
        report()
        shadow.setNotificationsEnabled(true)

        report()

        assertNull(subject.lastFailure)
    }

    @Test
    fun `it posts on the high-importance dispatch channel`() {
        report()

        assertEquals(AndroidAlertNotifier.CHANNEL_DISPATCH, posted().channelId)
    }

    @Test
    fun `the notification can be dismissed`() {
        report()

        assertEquals(0, posted().flags and Notification.FLAG_ONGOING_EVENT)
    }
}
