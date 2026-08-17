package com.checkyoursenior.guardian.emergency.siren

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SirenTest {
    private val clock = VirtualClock(startNanos = 7 * 3_600_000_000_000L)
    private val scheduler = VirtualScheduler(clock)
    private val player = RecordingSirenPlayer()

    private fun siren(config: SirenConfig = SirenConfig()) = Siren(player, scheduler, clock) { config }

    @Test
    fun `the siren opens at the audible floor rather than at silence or at full volume`() {
        siren().start()

        assertTrue("the alarm must be audible from its first instant", player.isSounding)
        assertEquals(0.05f, player.volumes.single(), 0f)
    }

    @Test
    fun `the gain reaches maximum after exactly three seconds and not before`() {
        siren().start()

        clock.advanceByMillis(2_900L)
        assertTrue("still ramping at 2.9 s, was ${player.volume}", player.volume < 1.0f)

        clock.advanceByMillis(100L)
        assertEquals(1.0f, player.volume, 0f)
    }

    @Test
    fun `the gain never falls and never leaves the zero to one range`() {
        siren().start()
        clock.advanceBySeconds(5.0)

        player.volumes.zipWithNext { previous, next ->
            assertTrue("the ramp rises: $previous then $next", next >= previous)
        }
        player.volumes.forEach { assertTrue("a gain outside 0..1: $it", it > 0f && it <= 1f) }
    }

    @Test
    fun `the ramp is perceptual, not linear — half way through it is not half way up`() {
        siren().start()
        clock.advanceBySeconds(1.5)

        val linearMidpoint = (0.05f + 1.0f) / 2f
        assertTrue(
            "half way through the ramp the gain was $linearMidpoint-ish, i.e. linear",
            player.volume < linearMidpoint,
        )
        assertTrue("but it must be well clear of the floor by now: ${player.volume}", player.volume > 0.15f)
    }

    @Test
    fun `holding at maximum costs no further work — the ramp disarms itself`() {
        siren().start()
        clock.advanceBySeconds(3.0)
        val stepsToFullVolume = player.volumes.size

        clock.advanceBySeconds(60.0)

        assertEquals(
            "a minute of siren must not be 600 pointless setVolume calls",
            stepsToFullVolume,
            player.volumes.size,
        )
        assertTrue("and it is still sounding", player.isSounding)
    }

    @Test
    fun `the gain is read from the clock, so a late step catches up rather than falling behind`() {
        val steps = mutableListOf<Long>()
        val stalling = StallingScheduler(scheduler) { steps += clock.nowNanos() }
        val siren = Siren(player, stalling, clock) { SirenConfig() }

        siren.start()
        clock.advanceByMillis(1_000L)
        stalling.fireOnce()

        assertEquals(SirenConfig().volumeAt(1_000_000_000L), player.volume, TOLERANCE)
        assertEquals(1, steps.size)
    }

    @Test
    fun `stop silences the siren and disarms the ramp`() {
        val siren = siren()
        siren.start()
        clock.advanceBySeconds(1.0)

        siren.stop()
        val volumesAtStop = player.volumes.size
        clock.advanceBySeconds(5.0)

        assertFalse(player.isSounding)
        assertFalse(siren.isSounding)
        assertEquals(listOf("start", "stop"), player.log)
        assertEquals("a stopped siren keeps ramping", volumesAtStop, player.volumes.size)
    }

    @Test
    fun `a second start while sounding does not restart the ramp`() {
        val siren = siren()
        siren.start()
        clock.advanceBySeconds(3.0)
        val volumesAtFullVolume = player.volumes.size

        siren.start()

        assertEquals("a second `start` reached the player", listOf("start"), player.log)
        assertEquals("and no second opening gain either", volumesAtFullVolume, player.volumes.size)
        assertEquals(1.0f, player.volume, 0f)
    }

    @Test
    fun `a second stop does nothing — releasing an AudioTrack twice throws`() {
        val siren = siren()
        siren.start()
        siren.stop()
        siren.stop()

        assertEquals(listOf("start", "stop"), player.log)
    }

    @Test
    fun `stopping something that never started does nothing`() {
        siren().stop()

        assertEquals(emptyList<String>(), player.log)
    }

    @Test
    fun `a siren can sound again after being stopped, from the floor`() {
        val siren = siren()
        siren.start()
        clock.advanceBySeconds(3.0)
        siren.stop()

        siren.start()

        assertEquals(listOf("start", "stop", "start"), player.log)
        assertEquals(0.05f, player.volume, 0f)
    }

    @Test
    fun `a ramp step already in flight when the siren is stopped is ignored`() {
        val leaky = LeakySirenScheduler()
        val siren = Siren(player, leaky, clock) { SirenConfig() }

        siren.start()
        clock.advanceBySeconds(2.0)
        siren.stop()
        leaky.fire()

        assertFalse(player.isSounding)
        assertEquals(listOf("start", "stop"), player.log)
        assertEquals("a stopped siren commanded a gain", 1, player.volumes.size)
        assertEquals(0f, siren.volume, 0f)
    }

    @Test
    fun `a quieter siren still ramps, to its own maximum`() {
        val quiet = SirenConfig(maxVolume = 0.4f)
        Siren(player, scheduler, clock) { quiet }.start()
        clock.advanceBySeconds(3.0)

        assertEquals(0.4f, player.volume, 0f)
    }

    @Test
    fun `a config with nothing to ramp opens at its maximum and arms no steps`() {
        val instant = SirenConfig(startVolume = 0.5f, maxVolume = 0.5f)
        Siren(player, scheduler, clock) { instant }.start()

        assertTrue(instant.isInstant)
        assertEquals(0.5f, player.volume, 0f)
        clock.advanceBySeconds(5.0)
        assertEquals("nothing left to ramp, so nothing scheduled", 1, player.volumes.size)
    }

    @Test
    fun `a ramp of zero length is instant, not a divide by zero`() {
        val instant = SirenConfig(rampNanos = 0L)
        Siren(player, scheduler, clock) { instant }.start()

        assertTrue(instant.isInstant)
        assertEquals(1.0f, player.volume, 0f)
        clock.advanceBySeconds(5.0)
        assertEquals("nothing left to ramp, so nothing scheduled", 1, player.volumes.size)
    }

    @Test
    fun `the curve is clamped at both ends`() {
        val config = SirenConfig()

        assertEquals(config.startVolume, config.volumeAt(-1L), 0f)
        assertEquals(config.startVolume, config.volumeAt(0L), 0f)
        assertEquals(config.maxVolume, config.volumeAt(config.rampNanos), 0f)
        assertEquals(config.maxVolume, config.volumeAt(Long.MAX_VALUE), 0f)
    }

    @Test
    fun `a gain of zero, a gain above full scale and a falling ramp are configuration errors`() {
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(startVolume = 0f) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(startVolume = 1.5f) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(maxVolume = 1.5f) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(maxVolume = 0f) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(startVolume = 0.9f, maxVolume = 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(rampNanos = -1L) }
        assertThrows(IllegalArgumentException::class.java) { SirenConfig(stepNanos = 0L) }
    }

    @Test
    fun `the ramp is thirty steps, not one per frame`() {
        siren().start()
        clock.advanceBySeconds(3.0)

        assertEquals(31, player.volumes.size)
    }

    @Test
    fun `the no-op player drops everything without complaint`() {
        val siren = Siren(SirenPlayer.None, scheduler, clock) { SirenConfig() }

        siren.start()
        clock.advanceBySeconds(3.0)
        assertTrue(siren.isSounding)
        siren.stop()
        assertFalse(siren.isSounding)
    }

    @Test
    fun `the siren reports the gain it last commanded`() {
        val siren = siren()
        assertEquals(0f, siren.volume, 0f)

        siren.start()
        assertEquals(0.05f, siren.volume, 0f)
        clock.advanceBySeconds(3.0)
        assertEquals(1.0f, siren.volume, 0f)
        assertNotEquals(0f, siren.volume)

        siren.stop()
        assertEquals(0f, siren.volume, 0f)
    }

    private companion object {
        const val TOLERANCE = 1e-4f
    }
}

private class StallingScheduler(
    private val delegate: Scheduler,
    private val onFire: () -> Unit,
) : Scheduler {
    private var periodic: (() -> Unit)? = null

    override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable =
        delegate.scheduleAfter(delayNanos, tag, task)

    override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable {
        periodic = task
        return Cancellable { periodic = null }
    }

    fun fireOnce() {
        onFire()
        periodic?.invoke()
    }
}

private class LeakySirenScheduler : Scheduler {
    private var task: (() -> Unit)? = null

    override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable =
        Cancellable { }

    override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable {
        this.task = task
        return Cancellable { }
    }

    fun fire() = checkNotNull(task).invoke()
}
