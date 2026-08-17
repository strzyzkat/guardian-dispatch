package com.checkyoursenior.guardian.service

import android.app.AlarmManager
import android.app.Application
import android.os.SystemClock
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class AndroidWatchdogPlatformTest {
    private lateinit var app: Application
    private lateinit var platform: AndroidWatchdogPlatform

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        platform = AndroidWatchdogPlatform(app)
    }

    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Test
    @Suppress("DEPRECATION")
    fun `the heartbeat is an exact elapsed-realtime wakeup fifteen minutes out`() {
        val armedAt = SystemClock.elapsedRealtime()

        platform.armHeartbeatAlarm()

        val scheduled = alarms.scheduledAlarms.single()
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, scheduled.type)
        assertEquals(armedAt + TimeUnit.MINUTES.toMillis(15), scheduled.triggerAtTime)
        assertNull(platform.lastExactAlarmRefusal)
    }

    @Test
    fun `arming twice replaces the alarm rather than stacking a second one`() {
        platform.armHeartbeatAlarm()
        platform.armHeartbeatAlarm()
        platform.armHeartbeatAlarm()

        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun `cancelling drops the pending alarm`() {
        platform.armHeartbeatAlarm()

        platform.cancelHeartbeatAlarm()

        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `the periodic check is unique, enqueued, and on a fifteen-minute period`() {
        platform.enqueuePeriodicCheck()

        val work = WorkManager.getInstance(app).getWorkInfosForUniqueWork("guardian-watchdog").get()
        val info = work.single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(TimeUnit.MINUTES.toMillis(15), info.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun `re-enqueuing keeps the existing schedule instead of cancelling and rescheduling`() {
        platform.enqueuePeriodicCheck()
        val first = WorkManager.getInstance(app).getWorkInfosForUniqueWork("guardian-watchdog").get().single().id

        platform.enqueuePeriodicCheck()

        val second = WorkManager.getInstance(app).getWorkInfosForUniqueWork("guardian-watchdog").get().single().id
        assertEquals(first, second)
    }

    @Test
    fun `cancelling drops the periodic work`() {
        platform.enqueuePeriodicCheck()

        platform.cancelPeriodicCheck()

        val info = WorkManager.getInstance(app).getWorkInfosForUniqueWork("guardian-watchdog").get().single()
        assertEquals(WorkInfo.State.CANCELLED, info.state)
    }

    @Test
    fun `the restart carries the action that tells the service to rebuild the sensor stack`() {
        val refusal = platform.startMonitoringService()

        val started = shadowOf(app).nextStartedService
        assertNull(refusal)
        assertNotNull(started)
        assertEquals(MonitoringService.ACTION_WATCHDOG_RESTART, started.action)
        assertEquals(MonitoringService::class.java.name, started.component?.className)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RefusingShadowAlarmManager::class])
class RefusedExactAlarmTest {
    @Test
    fun `a refused exact alarm degrades to an inexact one rather than crashing`() {
        val app = RuntimeEnvironment.getApplication()
        val platform = AndroidWatchdogPlatform(app)

        platform.armHeartbeatAlarm()

        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        assertEquals("the check still happens, just not to the second", 1, alarms.scheduledAlarms.size)
        assertNotNull(
            "and the diagnostics screen has to be able to say why checks are running late",
            platform.lastExactAlarmRefusal,
        )
    }
}
