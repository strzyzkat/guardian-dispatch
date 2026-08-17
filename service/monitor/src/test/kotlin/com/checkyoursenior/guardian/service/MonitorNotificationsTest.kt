package com.checkyoursenior.guardian.service

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MonitorNotificationsTest {
    private lateinit var context: Context
    private lateinit var notifications: MonitorNotifications

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        notifications = MonitorNotifications(context)
    }

    private fun Notification.title(): String? = extras.getString(Notification.EXTRA_TITLE)

    private fun Notification.text(): String? = extras.getString(Notification.EXTRA_TEXT)

    private fun status(state: MonitorUiState): Notification = notifications.buildStatus(state)

    @Test
    fun `monitoring reads as watching`() {
        val n = status(MonitorUiState(MonitorStatus.MONITORING))
        assertEquals("Guardian is watching", n.title())
    }

    @Test
    fun `paused says the user did it and how to undo it`() {
        val n = status(MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER))
        assertEquals("Paused by you", n.title())
        assertEquals("Tap to resume", n.text())
    }

    @Test
    fun `degraded names the missing sensor rather than saying degraded`() {
        val n = status(MonitorUiState(MonitorStatus.DEGRADED, MonitorDetail.NO_BAROMETER))
        assertEquals("Watching, but not at full strength", n.title())
        assertEquals("This phone has no pressure sensor", n.text())
    }

    @Test
    fun `problem says it is not watching, in those words`() {
        val n = status(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.STREAM_STALE))
        assertEquals("Guardian is NOT watching", n.title())
        assertEquals("The motion sensor has stopped sending readings", n.text())
    }

    @Test
    fun `every status has its own headline and its own icon`() {
        val headlines = mutableSetOf<String>()
        val icons = mutableSetOf<Int>()
        for (s in MonitorStatus.entries) {
            val n = status(MonitorUiState(s))
            val title = n.title()
            assertNotNull("$s has no headline", title)
            assertTrue("$s renders an empty headline", title!!.isNotBlank())
            headlines += title
            icons += n.smallIcon.resId
        }
        assertEquals("two statuses share a headline", MonitorStatus.entries.size, headlines.size)
        assertEquals("two statuses share an icon", MonitorStatus.entries.size, icons.size)
    }

    @Test
    fun `every detail has its own sub-line`() {
        val lines = mutableSetOf<String>()
        for (d in MonitorDetail.entries) {
            val text = status(MonitorUiState(MonitorStatus.DEGRADED, d)).text()
            assertNotNull("$d has no sub-line", text)
            assertTrue("$d renders an empty sub-line", text!!.isNotBlank())
            lines += text
        }
        assertEquals("two details share a sub-line", MonitorDetail.entries.size, lines.size)
    }

    @Test
    fun `a status with no detail still says something actionable`() {
        val n = status(MonitorUiState(MonitorStatus.PROBLEM))
        assertEquals("Open Guardian to see why", n.text())
    }

    @Suppress("DEPRECATION")
    @Test
    fun `the persistent notice is ongoing, silent and low priority`() {
        val n = status(MonitorUiState(MonitorStatus.MONITORING))
        assertTrue("the ongoing notice must be non-dismissible", n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(NotificationCompat.PRIORITY_LOW, n.priority)
        assertEquals(Notification.CATEGORY_STATUS, n.category)
        assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility)
        assertEquals(MonitorNotifications.CHANNEL_STATUS, n.channelId)
    }

    @Suppress("DEPRECATION")
    @Test
    fun `the problem alert is on its own high-importance channel`() {
        val problem = notifications.buildProblem(
            MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER),
        )
        assertEquals(MonitorNotifications.CHANNEL_PROBLEM, problem.channelId)
        assertNotEquals(MonitorNotifications.CHANNEL_STATUS, problem.channelId)
        assertEquals(NotificationCompat.PRIORITY_HIGH, problem.priority)
        assertEquals(Notification.CATEGORY_ERROR, problem.category)
        assertFalse(
            "the alert must be dismissible; the persistent notice carries the state",
            problem.flags and Notification.FLAG_ONGOING_EVENT != 0,
        )
        assertEquals("Guardian is NOT watching", problem.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Guardian cannot use this phone's motion sensor",
            problem.extras.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun `the two channels are created with the importances their jobs require`() {
        notifications.ensureChannels()
        val manager = context.getSystemService(NotificationManager::class.java)
        val statusChannel = manager.getNotificationChannel(MonitorNotifications.CHANNEL_STATUS)
        val problemChannel = manager.getNotificationChannel(MonitorNotifications.CHANNEL_PROBLEM)
        assertEquals(NotificationManager.IMPORTANCE_LOW, statusChannel.importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, problemChannel.importance)
        assertFalse("a permanent notice must not vibrate", statusChannel.shouldVibrate())
        assertTrue("a Broken state must be felt as well as seen", problemChannel.shouldVibrate())
    }

    @Test
    fun `ensureChannels is idempotent`() {
        notifications.ensureChannels()
        notifications.ensureChannels()
        val manager = context.getSystemService(NotificationManager::class.java)
        assertEquals(2, manager.notificationChannels.size)
    }

    @Test
    fun `a muted app still posts without throwing, and says it is muted`() {
        shadowOf(RuntimeEnvironment.getApplication() as Application)
            .denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(false)

        notifications.notifyStatus(status(MonitorUiState(MonitorStatus.MONITORING)))

        assertFalse("the UI has to be able to tell the user why they see nothing", notifications.notificationsEnabled())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RefusingShadowNotificationManager::class])
class RefusedNotificationTest {
    @Test
    fun `a refused post is recorded for diagnostics, not thrown at the monitoring path`() {
        val notifications = MonitorNotifications(RuntimeEnvironment.getApplication())
        notifications.notifyStatus(
            notifications.buildStatus(MonitorUiState(MonitorStatus.MONITORING)),
        )
        assertNotNull(
            "a dropped notification must be visible to the diagnostics screen",
            notifications.lastPostFailure,
        )
    }
}
