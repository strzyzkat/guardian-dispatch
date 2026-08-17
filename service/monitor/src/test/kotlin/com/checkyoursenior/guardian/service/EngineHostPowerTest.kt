package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.model.power.TierHistogram
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostPowerTest {
    private val h = EngineHostHarness()

    private val source get() = h.source
    private val host get() = h.host
    private val store get() = h.histogramStore

    @After
    fun tearDown() = h.tearDown()

    private fun stillSample() = ImuSample(
        timestampNanos = h.timeSource.nowNanos(),
        channel = SensorChannel.ACCELEROMETER,
        v0 = 0f,
        v1 = 0f,
        v2 = 9.80665f,
    )

    private fun tier(engine: FakeEngine, tier: SamplingTier) =
        h.onEngineThread { engine.emit(EngineEvent.TierRequested(atNanos = 1_000L, tier = tier)) }

    private fun snapshot(): PowerSnapshot = h.onEngineThreadReturning { host.powerSnapshot() }

    @Test
    fun `a running host accounts the tier it is actually in`() {
        h.startHost()
        h.idleFor(MINUTES_10)

        val tierNanos = snapshot().tierNanos
        assertTrue(
            "expected roughly ten minutes of VIGILANT, got ${tierNanos[SamplingTier.VIGILANT]}",
            tierNanos[SamplingTier.VIGILANT]!! >= MINUTES_10 * NANOS_PER_MILLI,
        )
        assertEquals(0L, tierNanos[SamplingTier.ARMED])
    }

    @Test
    fun `an escalation to ARMED reaches the histogram`() {
        val engine = h.startHost()
        tier(engine, SamplingTier.ARMED)
        h.idleFor(SECONDS_3)
        tier(engine, SamplingTier.VIGILANT)

        val armed = snapshot().tierNanos[SamplingTier.ARMED]!!
        assertTrue("ARMED was never accounted, got $armed ns", armed >= SECONDS_3 * NANOS_PER_MILLI)
    }

    @Test
    fun `the nightstand tier reaches the histogram too, and not only the engine's own`() {
        h.startHost()
        h.onEngineThread { source.push(stillSample()) }
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS + EngineHostHarness.TICK_MARGIN_MILLIS)
        h.settle()
        assertEquals(SamplingTier.DORMANT, source.currentTier)

        h.idleFor(MINUTES_10)

        val dormant = snapshot().tierNanos[SamplingTier.DORMANT]!!
        assertTrue("DORMANT was never accounted, got $dormant ns", dormant > 0L)
    }

    @Test
    fun `the window is persisted while running, not only at shutdown`() {
        h.startHost()
        h.idleFor(MINUTES_20)

        assertTrue("nothing was persisted while running", store.saves >= 1)
        assertTrue(TierHistogram.from(store.record).nanosIn(SamplingTier.VIGILANT) > 0L)
    }

    @Test
    fun `a stopped host closes its open interval into the store`() {
        h.startHost()
        h.idleFor(MINUTES_10)
        h.stopHost()

        assertTrue(TierHistogram.from(store.record).nanosIn(SamplingTier.VIGILANT) > 0L)
    }

    @Test
    fun `a restart continues the persisted window rather than starting a new one`() {
        h.startHost()
        h.idleFor(MINUTES_20)
        h.stopHost()
        val afterFirstRun = TierHistogram.from(store.record).nanosIn(SamplingTier.VIGILANT)

        h.host = h.newHost()
        h.startHost()
        h.idleFor(MINUTES_20)
        h.stopHost()

        val afterSecond = TierHistogram.from(store.record).nanosIn(SamplingTier.VIGILANT)
        assertTrue(
            "the second run started a fresh window: $afterFirstRun then $afterSecond",
            afterSecond > afterFirstRun,
        )
    }

    @Test
    fun `the sensing half of the snapshot is absent when the source does not measure itself`() {
        h.startHost()

        val snapshot = snapshot()
        assertNull(snapshot.batchDeliveries)
        assertNull(snapshot.estimatedWakeups)
    }

    @Test
    fun `the scheduler firings reach the snapshot`() {
        h.startHost()
        h.idleFor(MINUTES_10)

        assertTrue("no scheduler firings were counted", snapshot().schedulerFirings > 0L)
    }

    @Test
    fun `the engine's heartbeat reaches the snapshot`() {
        val engine = h.startHost()
        h.onEngineThread {
            engine.emit(
                EngineEvent.Heartbeat(
                    atNanos = h.timeSource.nowNanos(),
                    state = com.checkyoursenior.contract.EngineState.IDLE,
                    samplesProcessed = 12_345L,
                    droppedSamples = 6L,
                ),
            )
        }

        val snapshot = snapshot()
        assertEquals(12_345L, snapshot.samplesProcessed)
        assertEquals(6L, snapshot.droppedSamples)
    }

    @Test
    fun `a host that has never started reports an empty window rather than throwing`() {
        assertNotNull(host.powerSnapshot())
        assertEquals(0, host.powerSnapshot().windowDays)
    }

    @Test
    fun `a host that has never started reports no drain rather than none`() {
        assertTrue(
            "expected NaN before anything was measured, was ${host.batteryDrainPercentPerHour}",
            host.batteryDrainPercentPerHour.isNaN(),
        )
    }

    @Test
    fun `the drain the accounting measured is the drain Home reads`() {
        h.startHost()
        h.battery.capacityPercent = 80
        h.idleFor(MINUTES_20)
        h.battery.capacityPercent = 79
        h.idleFor(MINUTES_20)
        h.battery.capacityPercent = 78
        h.idleFor(MINUTES_20)

        val published = host.batteryDrainPercentPerHour
        val measured = snapshot().batteryDrainPercentPerHour
        assertTrue("nothing was ever published, was $published", published.isFinite())
        assertEquals("the field and the accounting must not disagree", measured, published, 1e-9)
        assertTrue("a discharging phone drains positively, was $published", published > 0.0)
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val SECONDS_3 = 3_000L
        const val MINUTES_10 = 600_000L
        const val MINUTES_20 = 1_200_000L
    }
}
