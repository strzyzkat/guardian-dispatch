package com.checkyoursenior.guardian.service

import android.content.Intent
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class WatchdogEntryPointsTest {
    private lateinit var app: TestApp

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as TestApp
        app.enabledStore.setEnabled(true)
        app.health.runningSinceNanos = MonitorHealthSource.NEVER
    }

    @Test
    fun `BOOT_COMPLETED restarts monitoring the user had enabled`() {
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(1, app.watchdogPlatform.starts)
        assertEquals(ServiceGapReason.DEVICE_REBOOTED, app.effects.gaps.single().reason)
    }

    @Test
    fun `BOOT_COMPLETED does nothing when the user had monitoring off`() {
        app.enabledStore.setEnabled(false)

        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(0, app.watchdogPlatform.starts)
        assertTrue(app.effects.gaps.isEmpty())
        assertEquals(listOf("cancelWork", "cancelAlarm"), app.watchdogPlatform.calls)
    }

    @Test
    fun `an app update restarts monitoring too`() {
        BootReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

        assertEquals(1, app.watchdogPlatform.starts)
    }

    @Test
    fun `the boot receiver ignores an intent it was not filtered for`() {
        BootReceiver().onReceive(app, Intent(Intent.ACTION_SCREEN_ON))

        assertEquals(0, app.watchdogPlatform.starts)
        assertTrue(app.watchdogPlatform.calls.isEmpty())
    }

    @Test
    fun `the heartbeat alarm runs a check and re-arms itself`() {
        HeartbeatReceiver().onReceive(app, Intent())

        assertEquals(WatchdogTrigger.HEARTBEAT_ALARM, app.effects.gaps.single().trigger)
        assertTrue("armAlarm" in app.watchdogPlatform.calls)
    }

    @Test
    fun `a healthy heartbeat check still re-arms the alarm`() {
        app.health.runningSinceNanos = 0L
        app.health.lastHeartbeatNanos = 0L

        HeartbeatReceiver().onReceive(app, Intent())

        assertTrue(app.effects.gaps.isEmpty())
        assertEquals(listOf("enqueue", "armAlarm"), app.watchdogPlatform.calls)
    }

    @Test
    fun `the periodic job runs a check`() {
        val result = runWatchdogWorker()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(WatchdogTrigger.PERIODIC_WORK, app.effects.gaps.single().trigger)
        assertEquals(1, app.watchdogPlatform.starts)
    }

    @Test
    fun `the periodic job succeeds even when the platform refuses the restart`() {
        app.watchdogPlatform.refusal = IllegalStateException("not allowed from background")

        assertEquals(ListenableWorker.Result.success(), runWatchdogWorker())
        assertEquals(1, app.watchdogPlatform.starts)
    }

    @Test
    fun `a healthy periodic job does not restart anything`() {
        app.health.runningSinceNanos = 0L
        app.health.lastHeartbeatNanos = 0L

        assertEquals(ListenableWorker.Result.success(), runWatchdogWorker())
        assertEquals(0, app.watchdogPlatform.starts)
    }

    private fun runWatchdogWorker(): ListenableWorker.Result =
        TestListenableWorkerBuilder<WatchdogWorker>(app).build().startWork().get()
}

@RunWith(RobolectricTestRunner::class)
@Config(application = UnwiredApp::class)
class UnwiredWatchdogTest {
    @Test
    fun `an Application without the watchdog seam fails loudly rather than silently doing nothing`() {
        val unwired = RuntimeEnvironment.getApplication()

        val thrown = assertThrows(IllegalStateException::class.java) {
            BootReceiver().onReceive(unwired, Intent(Intent.ACTION_BOOT_COMPLETED))
        }

        assertTrue(thrown.message.orEmpty().contains("WatchdogOwner"))
    }
}
