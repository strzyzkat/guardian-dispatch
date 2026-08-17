package com.checkyoursenior.guardian.service

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.checkyoursenior.contract.Cancellable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class HandlerSchedulerTest {
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var scheduler: HandlerScheduler

    @Before
    fun setUp() {
        thread = HandlerThread("test-engine").apply { start() }
        handler = Handler(thread.looper)
        scheduler = HandlerScheduler(handler)
    }

    @After
    fun tearDown() {
        thread.quit()
    }

    private fun idleFor(millis: Long) = shadowOf(thread.looper).idleFor(Duration.ofMillis(millis))

    @Test
    fun `a task does not run before its delay`() {
        var runs = 0
        scheduler.scheduleAfter(200.millis(), "tick") { runs++ }

        idleFor(199)

        assertEquals(0, runs)
    }

    @Test
    fun `a task runs once its delay elapses`() {
        var runs = 0
        scheduler.scheduleAfter(200.millis(), "tick") { runs++ }

        idleFor(200)

        assertEquals(1, runs)
    }

    @Test
    fun `a zero delay task runs after the current callback returns, never re-entrantly`() {
        val order = mutableListOf<String>()
        handler.post {
            scheduler.scheduleAfter(0L, "inner") { order += "inner" }
            order += "outer-returns"
        }

        idleFor(1)

        assertEquals(listOf("outer-returns", "inner"), order)
    }

    @Test
    fun `a sub-millisecond delay is rounded up rather than run immediately`() {
        var runs = 0
        scheduler.scheduleAfter(200_000L, "tick") { runs++ }

        shadowOf(thread.looper).idle()
        assertEquals(0, runs)

        idleFor(1)
        assertEquals(1, runs)
    }

    @Test
    fun `cancelling before the delay stops the task`() {
        var runs = 0
        val cancellable = scheduler.scheduleAfter(200.millis(), "tick") { runs++ }

        cancellable.cancel()
        idleFor(500)

        assertEquals(0, runs)
    }

    @Test
    fun `cancelling an already-run task is a no-op`() {
        var runs = 0
        val cancellable = scheduler.scheduleAfter(200.millis(), "tick") { runs++ }
        idleFor(200)

        cancellable.cancel()
        idleFor(500)

        assertEquals(1, runs)
    }

    @Test
    fun `a periodic task fires once per period`() {
        var runs = 0
        scheduler.schedulePeriodic(200.millis(), "tick") { runs++ }

        idleFor(1_000)

        assertEquals(5, runs)
    }

    @Test
    fun `a periodic task does not drift when a firing takes time`() {
        val firedAt = mutableListOf<Long>()
        val start = SystemClock.uptimeMillis()
        scheduler.schedulePeriodic(200.millis(), "tick") {
            firedAt += SystemClock.uptimeMillis() - start
            ShadowSystemClock.advanceBy(Duration.ofMillis(150))
        }

        idleFor(1_000)

        assertEquals(listOf(200L, 400L, 600L, 800L, 1_000L), firedAt)
    }

    @Test
    fun `a periodic task that falls a whole period behind skips the missed slots`() {
        val firedAt = mutableListOf<Long>()
        val start = SystemClock.uptimeMillis()
        scheduler.schedulePeriodic(200.millis(), "tick") {
            firedAt += SystemClock.uptimeMillis() - start
            if (firedAt.size == 1) ShadowSystemClock.advanceBy(Duration.ofMillis(700))
        }

        idleFor(1_400)

        assertEquals(listOf(200L, 1_100L, 1_300L), firedAt)
    }

    @Test
    fun `cancelling a periodic task stops it`() {
        var runs = 0
        val cancellable = scheduler.schedulePeriodic(200.millis(), "tick") { runs++ }

        idleFor(400)
        cancellable.cancel()
        idleFor(1_000)

        assertEquals(2, runs)
    }

    @Test
    fun `a periodic task cancelled from inside itself does not fire again, and queues nothing`() {
        var runs = 0
        var cancellable: Cancellable? = null
        cancellable = scheduler.schedulePeriodic(200.millis(), "tick") {
            runs++
            cancellable?.cancel()
        }

        idleFor(200)

        assertEquals(1, runs)
        assertEquals(Duration.ZERO, shadowOf(thread.looper).nextScheduledTaskTime)

        idleFor(1_000)
        assertEquals(1, runs)
    }

    @Test
    fun `tasks run on the handler thread, not the caller's`() {
        var oneShot: Thread? = null
        var periodic: Thread? = null
        scheduler.scheduleAfter(100.millis(), "one-shot") { oneShot = Thread.currentThread() }
        scheduler.schedulePeriodic(100.millis(), "periodic") { periodic = Thread.currentThread() }

        idleFor(100)

        assertEquals(thread, oneShot)
        assertEquals(thread, periodic)
        assertNotEquals(Thread.currentThread(), oneShot)
        assertTrue(thread.isAlive)
    }

    @Test
    fun `a scheduler that has run nothing has fired nothing`() {
        scheduler.scheduleAfter(100.millis(), "one-shot") {}
        scheduler.schedulePeriodic(100.millis(), "periodic") {}

        assertEquals(0L, scheduler.firings)
    }

    @Test
    fun `both one-shot and periodic tasks are counted as they fire`() {
        scheduler.scheduleAfter(100.millis(), "one-shot") {}
        scheduler.schedulePeriodic(100.millis(), "periodic") {}

        idleFor(300)

        assertEquals(4L, scheduler.firings)
    }

    @Test
    fun `a cancelled task is never counted, because it never woke anything`() {
        val cancellable = scheduler.scheduleAfter(100.millis(), "one-shot") {}
        cancellable.cancel()

        idleFor(300)

        assertEquals(0L, scheduler.firings)
    }

    @Test
    fun `a periodic cancelled midway stops adding to the count`() {
        var runs = 0
        lateinit var periodic: com.checkyoursenior.contract.Cancellable
        periodic = scheduler.schedulePeriodic(100.millis(), "periodic") {
            runs++
            if (runs == 2) periodic.cancel()
        }

        idleFor(500)

        assertEquals(2L, scheduler.firings)
    }

    private fun Int.millis(): Long = this * 1_000_000L
}
