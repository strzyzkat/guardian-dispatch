package com.checkyoursenior.guardian.feature.countdown

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
class CountdownNotificationsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val notifications = CountdownNotifications(context)

    private val manager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    private val shadowManager: ShadowNotificationManager
        get() = Shadows.shadowOf(manager)

    private fun posted(): Notification? =
        shadowManager.getNotification(CountdownNotifications.NOTIFICATION_ID)

    @Test
    fun the_countdown_gets_its_own_high_importance_channel() {
        notifications.ensureChannel()

        val channel = manager.getNotificationChannel(CountdownNotifications.CHANNEL_COUNTDOWN)
        assertNotNull("the countdown channel was never created", channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun the_countdown_channel_bypasses_do_not_disturb_and_shows_on_the_lock_screen() {
        notifications.ensureChannel()

        val channel = manager.getNotificationChannel(CountdownNotifications.CHANNEL_COUNTDOWN)

        assertTrue("Do Not Disturb would swallow the alert", channel.canBypassDnd())
        assertEquals(Notification.VISIBILITY_PUBLIC, channel.lockscreenVisibility)
    }

    @Test
    fun the_countdown_channel_is_not_one_of_the_monitor_channels() {
        notifications.ensureChannel()

        assertEquals("guardian.countdown", CountdownNotifications.CHANNEL_COUNTDOWN)
        assertNull(manager.getNotificationChannel("guardian.status"))
        assertNull(manager.getNotificationChannel("guardian.problem"))
    }

    @Test
    fun raising_posts_a_notification_carrying_a_full_screen_intent() {
        notifications.raise(INCIDENT)

        val notification = posted()
        assertNotNull("nothing was posted at all", notification)
        requireNotNull(notification)
        assertNotNull("no fullScreenIntent: the phone would never light up", notification.fullScreenIntent)
        assertEquals(CountdownNotifications.CHANNEL_COUNTDOWN, notification.channelId)
    }

    @Test
    fun the_category_is_alarm_and_never_call() {
        notifications.raise(INCIDENT)

        assertEquals(Notification.CATEGORY_ALARM, posted()!!.category)
    }

    @Test
    fun the_notification_says_something_on_its_own_because_the_full_screen_launch_may_be_refused() {
        notifications.raise(INCIDENT)

        val notification = posted()!!
        assertEquals("Did you fall?", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Tap to open. Guardian is about to call for help.",
            notification.extras.getString(Notification.EXTRA_TEXT),
        )
        assertNotNull("a heads-up with no tap target is a dead end", notification.contentIntent)
    }

    @Test
    fun the_notification_cannot_be_swiped_away_while_the_countdown_is_running() {
        notifications.raise(INCIDENT)

        val flags = posted()!!.flags
        assertTrue("the alert is dismissible", flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue("tapping it would cancel it", flags and Notification.FLAG_AUTO_CANCEL == 0)
    }

    @Test
    fun raising_creates_the_channel_even_if_nobody_called_ensureChannel() {
        notifications.raise(INCIDENT)

        assertNotNull(manager.getNotificationChannel(CountdownNotifications.CHANNEL_COUNTDOWN))
    }

    @Test
    fun dismissing_takes_the_notification_down() {
        notifications.raise(INCIDENT)
        assertNotNull(posted())

        notifications.dismiss(INCIDENT)

        assertNull("the countdown was settled and its notification stayed up", posted())
    }

    @Test
    fun a_second_incident_replaces_the_first_notification_rather_than_stacking() {
        notifications.raise(INCIDENT)
        notifications.raise("incident-2")

        assertEquals(1, shadowManager.allNotifications.size)
    }

    private companion object {
        const val INCIDENT = "incident-1"
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RefusingShadowNotificationManager::class])
class RefusedCountdownNotificationTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val notifications = CountdownNotifications(context)

    @Test
    fun a_refused_post_is_recorded_rather_than_thrown_or_swallowed() {
        notifications.raise("incident-1")

        assertNotNull("the refusal was swallowed into nothing", notifications.lastRaiseFailure)
    }

    @Test
    fun nothing_is_recorded_until_something_is_actually_refused() {
        assertNull(notifications.lastRaiseFailure)
    }
}

@Implements(NotificationManager::class)
class RefusingShadowNotificationManager : ShadowNotificationManager() {
    @Implementation
    override fun notify(tag: String?, id: Int, notification: Notification) {
        throw SecurityException("POST_NOTIFICATIONS denied")
    }
}
