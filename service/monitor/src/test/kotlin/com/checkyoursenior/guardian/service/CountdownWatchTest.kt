package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.emergency.countdown.Refusal
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CountdownWatchTest {
    private val watch = CountdownWatch()

    @Test
    fun `an awaiter suspended before the start is woken by it`() = runTest {
        watch.watch(DRILL)
        val started = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitStarted(DRILL) }

        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)

        assertTrue("the countdown started, so the drill may read its snapshot", started.await())
    }

    @Test
    fun `an awaiter suspended before the expiry is woken by it`() = runTest {
        watch.watch(DRILL)
        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)
        val resolved = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitResolved(DRILL) }

        watch.onExpired(DRILL)

        resolved.await()
    }

    @Test
    fun `a cancel resolves the watch`() = runTest {
        watch.watch(DRILL)
        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)
        val resolved = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitResolved(DRILL) }

        watch.onCancelled(DRILL)

        resolved.await()
    }

    @Test
    fun `the expiry resolves without waiting for the open window to close`() = runTest {
        watch.watch(DRILL)
        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)

        watch.onExpired(DRILL)

        watch.awaitResolved(DRILL)
    }

    @Test
    fun `callbacks after the resolution change nothing`() = runTest {
        watch.watch(DRILL)
        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)
        watch.onExpired(DRILL)

        watch.onRetracted(DRILL)
        watch.onClosed(DRILL)

        assertTrue(watch.awaitStarted(DRILL))
        watch.awaitResolved(DRILL)
    }

    @Test
    fun `a refused incident resolves rather than never starting`() = runTest {
        watch.watch(DRILL)
        val started = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitStarted(DRILL) }

        watch.onRefused(Refusal(DRILL, liveIncidentId = "incident-1000", reason = RefusalReason.COUNTDOWN_LIVE))

        assertFalse("a refused countdown never started, and the drill must be told so", started.await())
        watch.awaitResolved(DRILL)
    }

    @Test
    fun `an unwatched incident is not started and does not wait`() = runTest {
        assertFalse(watch.awaitStarted(DRILL))
        watch.awaitResolved(DRILL)
    }

    @Test
    fun `a replaced watch releases the awaiter it displaced`() = runTest {
        watch.watch(DRILL)
        val first = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitStarted(DRILL) }

        watch.watch("selftest-second")

        assertFalse("the displaced drill will never hear from the countdown again", first.await())
        watch.awaitResolved(DRILL)
    }

    @Test
    fun `another incident's countdown leaves this watch alone`() = runTest {
        watch.watch(DRILL)
        val started = async(start = CoroutineStart.UNDISPATCHED) { watch.awaitStarted(DRILL) }

        watch.onStarted("incident-1000", remainingNanos = 30_000_000_000L)
        watch.onExpired("incident-1000")
        watch.onClosed("incident-1000")

        runCurrent()
        assertFalse("still waiting for its own countdown", started.isCompleted)

        watch.onStarted(DRILL, remainingNanos = 30_000_000_000L)
        assertTrue(started.await())
    }

    private companion object {
        const val DRILL = "selftest-onboarding"
    }
}
