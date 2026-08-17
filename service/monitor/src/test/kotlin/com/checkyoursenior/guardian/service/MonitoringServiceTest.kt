package com.checkyoursenior.guardian.service

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, shadows = [RecordingShadowService::class])
class MonitoringServiceTest {
    private lateinit var app: TestApp
    private lateinit var controller: FakeMonitorController
    private var serviceController: ServiceController<MonitoringService>? = null

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as TestApp
        controller = FakeMonitorController()
        app.installed = controller
        RecordingShadowService.lastTypePassed = 0
        RecordingShadowService.throwOnStartForeground = null
    }

    private fun denyLocation() = shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )

    private fun grantLocation() = shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )

    @After
    fun tearDown() {
        serviceController?.destroy()
    }

    private fun start(action: String? = null, nullIntent: Boolean = false): Int {
        val created = serviceController ?: Robolectric.buildService(MonitoringService::class.java)
            .also { serviceController = it }
            .create()
        val intent = if (nullIntent) {
            null
        } else {
            created.get().let { svc ->
                when (action) {
                    null -> MonitoringService.startIntent(svc)
                    MonitoringService.ACTION_STOP -> MonitoringService.stopIntent(svc)
                    MonitoringService.ACTION_WATCHDOG_RESTART -> MonitoringService.watchdogRestartIntent(svc)
                    else -> error("no intent factory for $action")
                }
            }
        }
        val result = created.get().onStartCommand(intent, 0, 1)
        idle()
        return result
    }

    private fun service(): MonitoringService = requireNonNull(serviceController).get()

    private fun <T> requireNonNull(value: T?): T = value ?: error("service not built")

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun statusNotification(): Notification? =
        shadowOf(service()).lastForegroundNotification

    private fun renderedStatusText(): String? {
        val manager = RuntimeEnvironment.getApplication()
            .getSystemService(NotificationManager::class.java)
        return shadowOf(manager)
            .getNotification(MonitorNotifications.STATUS_NOTIFICATION_ID)
            ?.extras
            ?.getString(Notification.EXTRA_TEXT)
    }

    private fun posted(): List<Notification> {
        val manager = RuntimeEnvironment.getApplication()
            .getSystemService(NotificationManager::class.java)
        return shadowOf(manager).allNotifications
    }

    private fun postedOn(channel: String): List<Notification> =
        posted().filter { it.channelId == channel }

    private fun Notification.title(): String? = extras.getString(Notification.EXTRA_TITLE)

    @Test
    fun `a normal start command is sticky`() {
        assertEquals(Service.START_STICKY, start())
    }

    @Test
    fun `a sticky restart arrives with a null intent and still goes foreground`() {
        assertEquals(Service.START_STICKY, start(nullIntent = true))
        assertEquals("Guardian is watching", statusNotification()?.title())
        assertEquals(1, controller.starts)
    }

    @Test
    fun `a sticky restart says so in the notification`() {
        start(nullIntent = true)
        assertEquals(
            "This phone stopped Guardian. It has been restarted",
            statusNotification()?.extras?.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun `a flag that did not reach disk is said out loud, and keeps being said`() {
        app.enabledStore.persists = false

        start()
        controller.push(MonitorUiState(MonitorStatus.MONITORING))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Guardian may not restart itself if this phone is switched off", renderedStatusText())
    }

    @Test
    fun `a lost flag does not mask a phone that has stopped watching`() {
        app.enabledStore.persists = false

        start()
        controller.push(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.PERMISSION_REVOKED))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Guardian lost permission to read the motion sensor", renderedStatusText())
    }

    @Test
    fun `a later start that reaches disk clears the warning`() {
        app.enabledStore.persists = false
        start()

        app.enabledStore.persists = true
        start()
        controller.push(MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER))
        idle()
        controller.push(MonitorUiState(MonitorStatus.MONITORING))
        idle()

        assertEquals("Guardian is watching", renderedStatusText())
    }

    @Test
    fun `a lost flag is Degraded and not Broken`() {
        assertEquals(MonitorStatus.DEGRADED, MonitorDetail.ENABLED_FLAG_NOT_SAVED.status)
    }

    @Test
    fun `a flag that reached disk is not reported`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.MONITORING))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Guardian is watching", renderedStatusText())
    }

    @Test
    fun `a sticky restart does not overwrite a state that already explains itself`() {
        controller = FakeMonitorController(
            MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.PERMISSION_REVOKED),
        )
        app.installed = controller
        start(nullIntent = true)
        assertEquals(
            "Guardian lost permission to read the motion sensor",
            statusNotification()?.extras?.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun `starting promotes to foreground with the status notification`() {
        start()
        assertEquals(
            MonitorNotifications.STATUS_NOTIFICATION_ID,
            shadowOf(service()).lastForegroundNotificationId,
        )
        assertEquals(MonitorNotifications.CHANNEL_STATUS, statusNotification()?.channelId)
    }

    @Test
    fun `the service declares both foreground service types`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val info = context.packageManager.getServiceInfo(
            android.content.ComponentName(context, MonitoringService::class.java),
            PackageManager.GET_META_DATA,
        )
        val expected = ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        assertEquals(expected, info.foregroundServiceType and expected)
    }

    @Test
    fun `the promotion passes both types when location is granted`() {
        grantLocation()
        start()
        val expected = ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        assertEquals(expected, RecordingShadowService.lastTypePassed)
    }

    @Test
    fun `the promotion drops the location type when location is not granted`() {
        denyLocation()

        start()

        assertEquals(
            "asking for a foreground service type we cannot back is a SecurityException on API 34+, " +
                "and it kills the process",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH,
            RecordingShadowService.lastTypePassed,
        )
    }

    @Test
    fun `a refused promotion is reported rather than thrown`() {
        denyLocation()
        RecordingShadowService.throwOnStartForeground = SecurityException("refused by the platform")

        start()

        assertTrue(app.serviceDiagnostics.lastForegroundFailure is SecurityException)
    }

    @Test
    fun `the controller is started once however many start commands arrive`() {
        start()
        start()
        start()
        assertEquals(1, controller.starts)
    }

    @Test
    fun `every start command asks whether a countdown was interrupted`() {
        start()
        start(MonitoringService.ACTION_WATCHDOG_RESTART)

        assertEquals(2, app.resumptions.size)
    }

    @Test
    fun `the interrupted countdown is resumed before the engine is started`() {
        var startsWhenAsked = -1
        app.installedResumption = IncidentResumption {
            startsWhenAsked = controller.starts
            false
        }

        start()

        assertEquals("the sensors must not be live before resumption has had its turn", 0, startsWhenAsked)
        assertEquals(1, controller.starts)
    }

    @Test
    fun `a state change repaints the notification`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.DEGRADED, MonitorDetail.NO_GYROSCOPE))
        idle()
        assertEquals(
            "Watching, but not at full strength",
            postedOn(MonitorNotifications.CHANNEL_STATUS).last().title(),
        )
    }

    @Test
    fun `a problem state also posts the loud alert`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.STREAM_STALE))
        idle()
        assertEquals(1, postedOn(MonitorNotifications.CHANNEL_PROBLEM).size)
        assertEquals(
            "Guardian is NOT watching",
            postedOn(MonitorNotifications.CHANNEL_STATUS).last().title(),
        )
    }

    @Test
    fun `recovering from a problem clears the loud alert`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.STREAM_STALE))
        idle()
        controller.push(MonitorUiState(MonitorStatus.MONITORING))
        idle()
        assertTrue(
            "an unanswerable red alert must not outlive the problem",
            postedOn(MonitorNotifications.CHANNEL_PROBLEM).isEmpty(),
        )
    }

    @Test
    fun `a degraded state does not post the loud alert`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.DEGRADED, MonitorDetail.NO_BAROMETER))
        idle()
        assertTrue(
            "Degraded is amber, not red",
            postedOn(MonitorNotifications.CHANNEL_PROBLEM).isEmpty(),
        )
    }

    @Test
    fun `starting monitoring is what makes it come back after a reboot`() {
        assertTrue("a fresh install must not be monitoring", !app.enabledStore.enabled)

        start()

        assertTrue(app.enabledStore.enabled)
        assertEquals(listOf("enqueue", "armAlarm"), app.watchdogPlatform.calls)
    }

    @Test
    fun `an explicit stop is the only thing that clears the enabled flag`() {
        start()
        app.watchdogPlatform.calls.clear()

        start(action = MonitoringService.ACTION_STOP)

        assertTrue("the user meant it", !app.enabledStore.enabled)
        assertEquals(listOf("cancelWork", "cancelAlarm"), app.watchdogPlatform.calls)
    }

    @Test
    fun `a system kill does not clear the enabled flag`() {
        start()
        requireNonNull(serviceController).destroy()
        serviceController = null

        assertTrue(app.enabledStore.enabled)
    }

    @Test
    fun `a watchdog restart rebuilds the sensor stack rather than being ignored`() {
        start()
        assertEquals(1, controller.starts)

        start(action = MonitoringService.ACTION_WATCHDOG_RESTART)

        assertEquals("must re-register, not re-start", 1, controller.restarts)
        assertEquals("and must not double-start", 1, controller.starts)
    }

    @Test
    fun `a watchdog restart says so in the notification`() {
        start(action = MonitoringService.ACTION_WATCHDOG_RESTART)
        assertEquals(
            "This phone stopped Guardian. It has been restarted",
            statusNotification()?.extras?.getString(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun `a watchdog restart is still sticky`() {
        assertEquals(
            Service.START_STICKY,
            start(action = MonitoringService.ACTION_WATCHDOG_RESTART),
        )
    }

    @Test
    fun `an explicit stop is not sticky`() {
        start()
        assertEquals(Service.START_NOT_STICKY, start(action = MonitoringService.ACTION_STOP))
    }

    @Test
    fun `an explicit stop leaves nothing behind`() {
        start()
        controller.push(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.STREAM_STALE))
        idle()
        start(action = MonitoringService.ACTION_STOP)

        val shadow = shadowOf(service())
        assertTrue("must drop out of the foreground", shadow.isForegroundStopped)
        assertTrue("must take its notification with it", shadow.notificationShouldRemoved)
        assertTrue("must stop itself", shadow.isStoppedBySelf)
        assertEquals("must unregister the sensors", 1, controller.stops)
        assertTrue(
            "the red alert must not outlive the service",
            postedOn(MonitorNotifications.CHANNEL_PROBLEM).isEmpty(),
        )
    }

    @Test
    fun `a state pushed after shutdown repaints nothing`() {
        start()
        start(action = MonitoringService.ACTION_STOP)
        val before = posted().size
        controller.push(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.STREAM_STALE))
        idle()
        assertEquals(before, posted().size)
    }

    @Test
    fun `being destroyed by the system tears down as cleanly as being asked`() {
        start()
        requireNonNull(serviceController).destroy()
        serviceController = null
        assertEquals(1, controller.stops)
    }

    @Test
    fun `stopping twice is harmless`() {
        start()
        start(action = MonitoringService.ACTION_STOP)
        requireNonNull(serviceController).destroy()
        serviceController = null
        assertEquals(2, controller.stops)
    }

    @Test
    fun `monitoring holds no wakelock`() {
        start()
        assertNull(ShadowPowerManager.getLatestWakeLock())
    }

    @Test
    fun `no binder is offered`() {
        start()
        assertNull(service().onBind(null))
    }

    @Test
    fun `a publisher that throws repaints as broken rather than leaving a stale state`() {
        app.installed = ThrowingMonitorController()
        start()
        idle()
        assertEquals(
            "Guardian ran into a problem. Please open it",
            postedOn(MonitorNotifications.CHANNEL_STATUS).last()
                .extras.getString(Notification.EXTRA_TEXT),
        )
        assertEquals(1, postedOn(MonitorNotifications.CHANNEL_PROBLEM).size)
        assertTrue(app.serviceDiagnostics.lastPublishFailure is IllegalStateException)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, shadows = [RefusingShadowService::class])
class RefusedForegroundPromotionTest {
    @Test
    fun `a refused promotion alerts instead of crashing`() {
        val app = RuntimeEnvironment.getApplication() as TestApp
        app.installed = FakeMonitorController()
        val svc = Robolectric.buildService(MonitoringService::class.java).create()

        val result = svc.get().onStartCommand(MonitoringService.startIntent(svc.get()), 0, 1)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("a refusal is still a reason to keep trying", Service.START_STICKY, result)
        assertNotNull(
            "the failure must be readable by the diagnostics screen",
            app.serviceDiagnostics.lastForegroundFailure,
        )

        val posted = shadowOf(
            RuntimeEnvironment.getApplication().getSystemService(NotificationManager::class.java),
        ).allNotifications
        assertEquals(
            "the user has to be told the monitor never started",
            1,
            posted.count { it.channelId == MonitorNotifications.CHANNEL_PROBLEM },
        )
        assertEquals(
            "and told why, in words that point at the fix",
            "This phone would not let Guardian start",
            posted.last { it.channelId == MonitorNotifications.CHANNEL_STATUS }
                .extras.getString(Notification.EXTRA_TEXT),
        )
        assertEquals(
            "a service that cannot go foreground must not start the sensors",
            0,
            (app.installed as FakeMonitorController).starts,
        )
        assertTrue(
            "nor claim the user asked for monitoring, which would bring it back at boot",
            !app.enabledStore.enabled,
        )
        assertTrue(
            "and nothing may be scheduled on the strength of a start that never happened",
            app.watchdogPlatform.calls.isEmpty(),
        )
        assertEquals(
            "resumption is the one thing that still runs: this refusal is what a background start " +
                "from the boot receiver looks like, the countdown needs nothing from this service, " +
                "and the watchdog retry is fifteen minutes against resumption's five",
            1,
            app.resumptions.size,
        )
        svc.destroy()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = UnwiredApp::class)
class UnwiredApplicationTest {
    @Test
    fun `an application that forgot the seam fails loudly at create`() {
        val thrown = assertThrows(IllegalStateException::class.java) {
            Robolectric.buildService(MonitoringService::class.java).create()
        }
        assertTrue(
            "the message must name the interface to implement, or it is not actionable",
            thrown.message.orEmpty().contains("MonitorControllerOwner"),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class NotificationsComeFromTheGraphTest {
    @Test
    fun `the service takes its notifications from the application rather than building one`() {
        val app = RuntimeEnvironment.getApplication() as TestApp
        assertFalse("nothing has asked for it yet", app.notificationsWereTaken)

        Robolectric.buildService(MonitoringService::class.java).create()

        assertTrue(
            "the service built its own MonitorNotifications, so its failures are unreadable",
            app.notificationsWereTaken,
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = UndiagnosedApp::class)
class UndiagnosedApplicationTest {
    @Test
    fun `an application that forgot only the diagnostics seam still fails loudly`() {
        val thrown = assertThrows(IllegalStateException::class.java) {
            Robolectric.buildService(MonitoringService::class.java).create()
        }

        assertTrue(
            "the message must name the interface to implement, or it is not actionable",
            thrown.message.orEmpty().contains("ServiceDiagnosticsOwner"),
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = HalfWiredApp::class)
class HalfWiredApplicationTest {
    @Test
    fun `an application that forgot only the resumer still fails loudly`() {
        val thrown = assertThrows(IllegalStateException::class.java) {
            Robolectric.buildService(MonitoringService::class.java).create()
        }

        assertTrue(
            "the message must name the interface to implement, or it is not actionable",
            thrown.message.orEmpty().contains("UnresolvedIncidentOwner"),
        )
    }
}
