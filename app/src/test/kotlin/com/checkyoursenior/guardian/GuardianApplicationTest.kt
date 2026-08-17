package com.checkyoursenior.guardian

import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.service.AndroidRetentionSchedule
import com.checkyoursenior.guardian.service.DataRetentionOwner
import com.checkyoursenior.guardian.service.EngineHost
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorHealthSource
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.UnresolvedIncidentOwner
import com.checkyoursenior.guardian.service.UnresolvedIncidentResumer
import com.checkyoursenior.guardian.service.WatchdogAction
import com.checkyoursenior.guardian.service.WatchdogOwner
import com.checkyoursenior.guardian.service.WatchdogTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GuardianApplicationTest {
    private val application = RuntimeEnvironment.getApplication()

    private val owner get() = application as MonitorControllerOwner

    private val watchdogOwner get() = application as WatchdogOwner

    @Test
    fun `the application comes up and arms retention, and does not need WorkManager to do it`() {
        assertTrue("the application must come up", application is DataRetentionOwner)
        assertNotNull((application as DataRetentionOwner).dataRetention)
    }

    @Test
    fun `starting the application arms the daily sweep`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(application)

        application.onCreate()

        assertEquals(
            "it is a scheduled promise or it is nothing — see the two halves that were built " +
                "and never ran",
            1,
            WorkManager.getInstance(application)
                .getWorkInfosForUniqueWork(AndroidRetentionSchedule.WORK_NAME)
                .get()
                .size,
        )
    }

    @Test
    fun `the manifest names an application the service can resolve a controller through`() {
        assertTrue("the manifest's application is ${application::class}", application is MonitorControllerOwner)
    }

    @Test
    fun `and the same application answers the boot receiver, the alarm and the worker`() {
        assertTrue("the manifest's application is ${application::class}", application is WatchdogOwner)
        assertNotNull(watchdogOwner.watchdog)
    }

    @Test
    fun `the real watchdog over the real host finds an absent monitor`() {
        val host = owner.monitorController as EngineHost
        assertEquals(MonitorHealthSource.NEVER, host.runningSinceNanos)

        val verdict = watchdogOwner.watchdog.assess(0L, WatchdogTrigger.BOOT)

        assertEquals(WatchdogAction.STAND_DOWN, verdict.action)
    }

    @Test
    fun `Hilt injects the real EngineHost`() {
        val controller = owner.monitorController

        assertTrue("expected an EngineHost, got ${controller::class}", controller is EngineHost)
    }

    @Test
    fun `the same application answers the full-screen countdown activity`() {
        assertTrue("the manifest's application is ${application::class}", application is CountdownSessionOwner)

        val session = (application as CountdownSessionOwner).countdownSession
        assertEquals(CountdownPhase.IDLE, session.state.value.phase)
    }

    @Test
    fun `the same application answers the boot path's question about an interrupted countdown`() {
        assertTrue("the manifest's application is ${application::class}", application is UnresolvedIncidentOwner)

        val resumption = (application as UnresolvedIncidentOwner).unresolvedIncidents

        assertTrue("expected the real resumer, got ${resumption::class}", resumption is UnresolvedIncidentResumer)
        assertFalse(resumption.resumeIfPending())
    }

    @Test
    fun `the freshly built host is not yet claiming to watch anything`() {
        val state = owner.monitorController.state.value

        assertEquals(MonitorStatus.PAUSED, state.status)
        assertEquals(MonitorDetail.PAUSED_BY_USER, state.detail)
    }
}
