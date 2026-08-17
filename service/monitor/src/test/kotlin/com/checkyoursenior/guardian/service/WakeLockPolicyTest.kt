package com.checkyoursenior.guardian.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeLockPolicyTest {
    private val clock = SettableClock()
    private val gate = RecordingWakeLockGate(clock)
    private val policy = WakeLockPolicy(gate, clock)

    private val fiveSeconds = 5_000_000_000L
    private val thirtySeconds = 30_000_000_000L

    @Test
    fun `a policy nobody is holding never touches the lock`() {
        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
        assertEquals(emptyList<String>(), gate.calls)
        assertFalse(gate.isHeld)
    }

    @Test
    fun `releasing a reason nobody holds is silent`() {
        policy.release(WakeReason.ARMED)

        assertEquals(emptyList<String>(), gate.calls)
    }

    @Test
    fun `releaseAll on an idle policy is silent too`() {
        policy.releaseAll()

        assertEquals(emptyList<String>(), gate.calls)
    }

    @Test
    fun `holding a reason acquires the lock with that reason's timeout`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)

        assertEquals(setOf(WakeReason.ARMED), policy.heldReasons)
        assertEquals(listOf(fiveSeconds), gate.acquisitions)
        assertTrue(gate.isHeld)
    }

    @Test
    fun `releasing the only holder releases the lock`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)
        policy.release(WakeReason.ARMED)

        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
        assertEquals(listOf("acquire", "release"), gate.calls)
        assertFalse(gate.isHeld)
    }

    @Test
    fun `every hold must carry a timeout`() {
        assertThrows(IllegalArgumentException::class.java) { policy.hold(WakeReason.ARMED, 0L) }
        assertThrows(IllegalArgumentException::class.java) { policy.hold(WakeReason.ARMED, -1L) }
        assertEquals(emptyList<String>(), gate.calls)
        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
    }

    @Test
    fun `re-holding the same reason refreshes the deadline rather than stacking a second holder`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)
        clock.nanos += 2_000_000_000L
        policy.hold(WakeReason.ARMED, fiveSeconds)

        assertEquals(listOf(fiveSeconds, fiveSeconds), gate.acquisitions)
        policy.release(WakeReason.ARMED)
        assertFalse(gate.isHeld)
    }

    @Test
    fun `a second reason does not release the lock the first one is holding`() {
        policy.hold(WakeReason.COUNTDOWN, thirtySeconds)
        policy.hold(WakeReason.ARMED, fiveSeconds)
        policy.release(WakeReason.ARMED)

        assertEquals(setOf(WakeReason.COUNTDOWN), policy.heldReasons)
        assertTrue("the countdown lost its wakelock to ARMED's release", gate.isHeld)
    }

    @Test
    fun `the lock always carries the furthest deadline of the reasons still holding`() {
        policy.hold(WakeReason.COUNTDOWN, thirtySeconds)
        policy.hold(WakeReason.ARMED, fiveSeconds)

        assertEquals(listOf(thirtySeconds, thirtySeconds), gate.acquisitions)

        clock.nanos += 1_000_000_000L
        policy.release(WakeReason.ARMED)
        assertEquals(thirtySeconds - 1_000_000_000L, gate.acquisitions.last())
    }

    @Test
    fun `releaseAll drops every holder at once`() {
        policy.hold(WakeReason.COUNTDOWN, thirtySeconds)
        policy.hold(WakeReason.ARMED, fiveSeconds)

        policy.releaseAll()

        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
        assertFalse(gate.isHeld)
        assertEquals("release", gate.calls.last())
    }

    @Test
    fun `a holder whose deadline has passed is no longer holding anything`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)
        clock.nanos += fiveSeconds

        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
        assertFalse(gate.isHeld)
        assertEquals(listOf("acquire"), gate.calls)
    }

    @Test
    fun `a deadline exactly reached counts as expired, not as one nanosecond of grace`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)
        policy.hold(WakeReason.COUNTDOWN, thirtySeconds)
        clock.nanos += fiveSeconds

        policy.release(WakeReason.COUNTDOWN)

        assertEquals(listOf("acquire", "acquire", "release"), gate.calls)
        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
    }

    @Test
    fun `an expired holder is not re-acquired when a live one lets go`() {
        policy.hold(WakeReason.ARMED, fiveSeconds)
        policy.hold(WakeReason.COUNTDOWN, thirtySeconds)
        clock.nanos += fiveSeconds + 1

        policy.release(WakeReason.COUNTDOWN)

        assertEquals(emptySet<WakeReason>(), policy.heldReasons)
        assertFalse(gate.isHeld)
        assertEquals(listOf("acquire", "acquire", "release"), gate.calls)
    }

    @Test
    fun `holdAtLeast extends a deadline and never pulls one in`() {
        policy.holdAtLeast(WakeReason.COUNTDOWN, 31_000_000_000L)
        policy.holdAtLeast(WakeReason.COUNTDOWN, 1_000_000_000L)

        clock.nanos += thirtySeconds
        assertTrue("the shorter ask won", gate.isHeld)
    }

    @Test
    fun `holdAtLeast takes the lock when nothing holds it`() {
        policy.holdAtLeast(WakeReason.DISPATCH, 5_000_000_000L)

        assertTrue(gate.isHeld)
        assertEquals(setOf(WakeReason.DISPATCH), policy.heldReasons)
    }

    @Test
    fun `holdAtLeast extends a deadline that has already lapsed`() {
        policy.holdAtLeast(WakeReason.COUNTDOWN, 1_000_000_000L)
        clock.nanos += 2_000_000_000L
        assertFalse(gate.isHeld)

        policy.holdAtLeast(WakeReason.COUNTDOWN, 5_000_000_000L)

        assertTrue(gate.isHeld)
    }

    @Test
    fun `a hold with no time in it is refused, however it is asked for`() {
        assertThrows(IllegalArgumentException::class.java) {
            policy.holdAtLeast(WakeReason.COUNTDOWN, 0L)
        }
    }
}
