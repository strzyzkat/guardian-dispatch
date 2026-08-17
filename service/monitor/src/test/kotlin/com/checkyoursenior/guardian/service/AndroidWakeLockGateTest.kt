package com.checkyoursenior.guardian.service

import android.os.Looper
import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RecordingShadowPowerManager::class])
class AndroidWakeLockGateTest {
    private val gate = AndroidWakeLockGate(RuntimeEnvironment.getApplication())

    private val fiveSeconds = 5_000_000_000L

    private fun latestWakeLock(): PowerManager.WakeLock =
        requireNotNull(ShadowPowerManager.getLatestWakeLock()) { "no wakelock was ever created" }

    private fun advance(duration: Duration) = shadowOf(Looper.getMainLooper()).idleFor(duration)

    @Test
    fun `nothing is held until something asks`() {
        assertFalse(gate.isHeld)
    }

    @Test
    fun `acquire takes a wakelock and release lets it go`() {
        gate.acquire(fiveSeconds)
        assertTrue(gate.isHeld)
        assertTrue("the gate reported held without taking a platform wakelock", latestWakeLock().isHeld)

        gate.release()

        assertFalse(gate.isHeld)
        assertFalse(latestWakeLock().isHeld)
    }

    @Test
    fun `the wakelock is a PARTIAL one`() {
        gate.acquire(fiveSeconds)

        assertEquals(PowerManager.PARTIAL_WAKE_LOCK, RecordingShadowPowerManager.lastLevelRequested)
    }

    @Test
    fun `the tag names the app, so a battery trace can attribute the hold`() {
        gate.acquire(fiveSeconds)

        assertEquals("com.checkyoursenior.guardian:monitor", shadowOf(latestWakeLock()).tag)
    }

    @Test
    fun `the lock is not reference counted, so one release always means released`() {
        gate.acquire(fiveSeconds)
        gate.acquire(fiveSeconds)

        assertFalse(shadowOf(latestWakeLock()).isReferenceCounted)
        gate.release()
        assertFalse(gate.isHeld)
    }

    @Test
    fun `releasing a lock that is not held is safe`() {
        gate.release()
        gate.acquire(fiveSeconds)
        gate.release()
        gate.release()

        assertFalse(gate.isHeld)
    }

    @Test
    fun `the lock lets go on its own when the timeout passes`() {
        gate.acquire(fiveSeconds)
        assertTrue(gate.isHeld)

        advance(Duration.ofNanos(fiveSeconds).plusMillis(1))

        assertFalse(gate.isHeld)
    }

    @Test
    fun `a fresh acquire moves the deadline out rather than being ignored`() {
        gate.acquire(fiveSeconds)
        advance(Duration.ofSeconds(4))
        gate.acquire(fiveSeconds)

        advance(Duration.ofSeconds(2))

        assertTrue(gate.isHeld)
    }

    @Test
    fun `a sub-millisecond remainder still leaves the processor held`() {
        gate.acquire(400_000L)

        assertTrue(gate.isHeld)
    }
}
