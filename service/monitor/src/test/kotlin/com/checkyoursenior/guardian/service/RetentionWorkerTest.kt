package com.checkyoursenior.guardian.service

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class RetentionWorkerTest {
    private lateinit var app: TestApp

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as TestApp
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @Test
    fun `the daily job sweeps`() {
        assertEquals(ListenableWorker.Result.success(), runWorker())

        assertEquals(1, app.sweeps.size)
    }

    @Test
    fun `a sweep that removed nothing is still a success`() {
        repeat(times = 2) { assertEquals(ListenableWorker.Result.success(), runWorker()) }

        assertEquals(2, app.sweeps.size)
    }

    @Test
    fun `the schedule is daily, and battery-aware`() {
        AndroidRetentionSchedule(app).enqueueDailySweep()

        val work = enqueued()
        assertEquals(
            TimeUnit.HOURS.toMillis(AndroidRetentionSchedule.PERIOD_HOURS),
            work.periodicityInfo?.repeatIntervalMillis,
        )
        assertTrue(
            "two deletes are worth deferring on a phone that is nearly flat; a fall detector is not",
            work.constraints.requiresBatteryNotLow(),
        )
        assertTrue(
            "retention is a promise to a person about their own data, so it must not wait for an " +
                "idle window a pocketed phone may never reach",
            !work.constraints.requiresDeviceIdle(),
        )
    }

    @Test
    fun `arming twice leaves the pending sweep where it is`() {
        val schedule = AndroidRetentionSchedule(app)
        schedule.enqueueDailySweep()
        val first = enqueued().id

        schedule.enqueueDailySweep()

        assertEquals("KEEP, never REPLACE — see this test's comment", first, enqueued().id)
        assertEquals(1, WorkManager.getInstance(app).getWorkInfosForUniqueWork(WORK_NAME).get().size)
    }

    @Test
    fun `the schedule that schedules nothing is inert and says so`() {
        RetentionSchedule.None.enqueueDailySweep()

        assertTrue(WorkManager.getInstance(app).getWorkInfosForUniqueWork(WORK_NAME).get().isEmpty())
    }

    private fun runWorker(): ListenableWorker.Result =
        TestListenableWorkerBuilder<RetentionWorker>(app).build().startWork().get()

    private fun enqueued(): WorkInfo =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(WORK_NAME).get().single()

    private companion object {
        val WORK_NAME = AndroidRetentionSchedule.WORK_NAME

        val POLICY = ExistingPeriodicWorkPolicy.KEEP
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = UnwiredApp::class)
class UnwiredRetentionApplicationTest {
    @Test
    fun `an Application that forgot the retention seam fails loudly rather than keeping data for ever`() {
        val app = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)

        val thrown = assertThrows(ExecutionException::class.java) {
            TestListenableWorkerBuilder<RetentionWorker>(app).build().startWork().get()
        }

        assertTrue("expected the seam's own message, got: $thrown", thrown.cause is IllegalStateException)
        assertTrue(thrown.cause?.message.orEmpty().contains("DataRetentionOwner"))
    }
}
