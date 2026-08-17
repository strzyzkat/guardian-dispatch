package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.guardian.model.power.TierHistogram
import com.checkyoursenior.guardian.model.power.TierHistogramRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerDiagnosticsTest {
    private val battery = FakeBatteryLevelReader()
    private val store = FakeTierHistogramStore()
    private val wallClock = MutableWallClock()
    private val power = PowerDiagnostics(battery, store, wallClock)

    private val flushPeriod = 15 * MINUTE_NANOS

    @Test
    fun `a tier change closes the interval it ends and opens the next`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTier(HOUR_NANOS, SamplingTier.ARMED)
        power.onTier(HOUR_NANOS + 3 * MINUTE_NANOS, SamplingTier.VIGILANT)

        val snapshot = power.snapshot(HOUR_NANOS + 3 * MINUTE_NANOS, null, 0L, null)

        assertEquals(HOUR_NANOS, snapshot.tierNanos[SamplingTier.VIGILANT])
        assertEquals(3 * MINUTE_NANOS, snapshot.tierNanos[SamplingTier.ARMED])
        assertEquals(0L, snapshot.tierNanos[SamplingTier.DORMANT])
    }

    @Test
    fun `the interval still open is included in the snapshot`() {
        power.start(0L, SamplingTier.VIGILANT)

        val snapshot = power.snapshot(HOUR_NANOS, null, 0L, null)

        assertEquals(HOUR_NANOS, snapshot.tierNanos[SamplingTier.VIGILANT])
    }

    @Test
    fun `a snapshot does not close the interval it reports`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.snapshot(HOUR_NANOS, null, 0L, null)
        power.snapshot(HOUR_NANOS, null, 0L, null)

        assertEquals(
            HOUR_NANOS,
            power.snapshot(HOUR_NANOS, null, 0L, null).tierNanos[SamplingTier.VIGILANT],
        )
    }

    @Test
    fun `the DORMANT tier is accounted like any other`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTier(MINUTE_NANOS, SamplingTier.DORMANT)

        val snapshot = power.snapshot(MINUTE_NANOS + 8 * HOUR_NANOS, null, 0L, null)

        assertEquals(8 * HOUR_NANOS, snapshot.tierNanos[SamplingTier.DORMANT])
    }

    @Test
    fun `a tier change before start is ignored rather than accounted against nothing`() {
        power.onTier(HOUR_NANOS, SamplingTier.ARMED)

        val snapshot = power.snapshot(HOUR_NANOS, null, 0L, null)

        assertEquals(0L, snapshot.tierNanos[SamplingTier.ARMED])
        assertEquals(0, snapshot.windowDays)
    }

    @Test
    fun `a clock that goes backwards advances the mark without recording a negative`() {
        power.start(HOUR_NANOS, SamplingTier.VIGILANT)

        power.onTier(0L, SamplingTier.ARMED)

        val snapshot = power.snapshot(MINUTE_NANOS, null, 0L, null)
        assertEquals(0L, snapshot.tierNanos[SamplingTier.VIGILANT])
        assertEquals(MINUTE_NANOS, snapshot.tierNanos[SamplingTier.ARMED])
    }

    @Test
    fun `start continues the persisted window rather than beginning a new one`() {
        store.record = TierHistogramRecord(
            listOf(TierHistogramRecord.Day(DAY_ZERO, mapOf("VIGILANT" to HOUR_NANOS))),
        )

        power.start(0L, SamplingTier.VIGILANT)

        assertEquals(1, store.loads)
        val snapshot = power.snapshot(0L, null, 0L, null)
        assertEquals(HOUR_NANOS, snapshot.tierNanos[SamplingTier.VIGILANT])
    }

    @Test
    fun `the window is flushed on a period and not on every tick`() {
        power.start(0L, SamplingTier.VIGILANT)

        var now = 0L
        while (now < flushPeriod) {
            now += 200_000_000L
            power.onTick(now)
        }

        assertEquals(1, store.saves)
    }

    @Test
    fun `the flush is not scheduled before its period has elapsed`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(flushPeriod - 1)

        assertEquals(0, store.saves)
    }

    @Test
    fun `the flush persists what has accrued so a process kill loses only the last period`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(flushPeriod)

        val persisted = TierHistogram.from(store.record)
        assertEquals(flushPeriod, persisted.nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun `stop closes the open interval and persists it`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.stop(HOUR_NANOS)

        assertEquals(1, store.saves)
        assertEquals(HOUR_NANOS, TierHistogram.from(store.record).nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun `stop while not running writes nothing`() {
        power.stop(HOUR_NANOS)

        assertEquals(0, store.saves)
    }

    @Test
    fun `a tick while not running writes nothing`() {
        power.onTick(HOUR_NANOS)

        assertEquals(0, store.saves)
    }

    @Test
    fun `a day boundary puts the time on two days and the window counts both`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(flushPeriod)
        wallClock.advanceDays(1)
        power.onTick(2 * flushPeriod)

        val snapshot = power.snapshot(2 * flushPeriod, null, 0L, null)
        assertEquals(2, snapshot.windowDays)
        assertEquals(2 * flushPeriod, snapshot.tierNanos[SamplingTier.VIGILANT])
    }

    @Test
    fun `the battery is sampled every fifteen minutes and the drain is percent per hour`() {
        power.start(0L, SamplingTier.VIGILANT)
        battery.capacityPercent = 80

        power.onTick(0L)
        battery.capacityPercent = 79
        power.onTick(flushPeriod)
        power.onTick(2 * flushPeriod)
        battery.capacityPercent = 78
        power.onTick(3 * flushPeriod)
        power.onTick(4 * flushPeriod)

        val snapshot = power.snapshot(4 * flushPeriod, null, 0L, null)
        assertEquals(5, snapshot.batterySampleCount)
        assertEquals(2.0, snapshot.batteryDrainPercentPerHour, 1e-9)
    }

    @Test
    fun `a battery reading inside the sample period is not taken`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(0L)
        power.onTick(flushPeriod - 1)

        assertEquals(1, power.snapshot(flushPeriod, null, 0L, null).batterySampleCount)
    }

    @Test
    fun `one sample is not a rate`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(0L)

        val drain = power.snapshot(0L, null, 0L, null).batteryDrainPercentPerHour
        assertTrue("expected NaN until two samples exist, was $drain", drain.isNaN())
    }

    @Test
    fun `charging discards the window rather than merely pausing it`() {
        power.start(0L, SamplingTier.VIGILANT)
        battery.capacityPercent = 50
        power.onTick(0L)
        power.onTick(flushPeriod)

        battery.isCharging = true
        power.onTick(2 * flushPeriod)

        val snapshot = power.snapshot(2 * flushPeriod, null, 0L, null)
        assertEquals(0, snapshot.batterySampleCount)
        assertTrue(snapshot.batteryDrainPercentPerHour.isNaN())
    }

    @Test
    fun `unplugging starts a fresh window rather than resuming the old one`() {
        power.start(0L, SamplingTier.VIGILANT)
        battery.capacityPercent = 50
        power.onTick(0L)
        battery.isCharging = true
        power.onTick(flushPeriod)

        battery.isCharging = false
        battery.capacityPercent = 90
        power.onTick(2 * flushPeriod)
        battery.capacityPercent = 89
        power.onTick(3 * flushPeriod)

        val snapshot = power.snapshot(3 * flushPeriod, null, 0L, null)
        assertEquals(2, snapshot.batterySampleCount)
        assertEquals(4.0, snapshot.batteryDrainPercentPerHour, 1e-9)
    }

    @Test
    fun `the battery window is six hours`() {
        power.start(0L, SamplingTier.VIGILANT)
        var now = 0L
        var percent = 100
        repeat(29) {
            battery.capacityPercent = percent--
            power.onTick(now)
            now += flushPeriod
        }

        val snapshot = power.snapshot(now, null, 0L, null)
        assertEquals(25, snapshot.batterySampleCount)
        assertEquals(4.0, snapshot.batteryDrainPercentPerHour, 1e-9)
    }

    @Test
    fun `a battery that will not report a capacity is not recorded as a reading`() {
        power.start(0L, SamplingTier.VIGILANT)
        battery.capacityPercent = BatteryLevelReader.UNKNOWN

        power.onTick(0L)
        power.onTick(flushPeriod)

        val snapshot = power.snapshot(flushPeriod, null, 0L, null)
        assertEquals(0, snapshot.batterySampleCount)
        assertTrue(snapshot.batteryDrainPercentPerHour.isNaN())
    }

    @Test
    fun `stopping drops the battery window so a gap in monitoring is not attributed to us`() {
        power.start(0L, SamplingTier.VIGILANT)
        power.onTick(0L)
        power.onTick(flushPeriod)
        power.stop(flushPeriod)

        power.start(6 * HOUR_NANOS, SamplingTier.VIGILANT)
        power.onTick(6 * HOUR_NANOS)

        assertEquals(1, power.snapshot(6 * HOUR_NANOS, null, 0L, null).batterySampleCount)
    }

    @Test
    fun `the wakeup estimate is batch deliveries plus scheduler firings`() {
        power.start(0L, SamplingTier.VIGILANT)

        val snapshot = power.snapshot(0L, sensingDiagnostics(batchDeliveries = 1_800L), 240L, null)

        assertEquals(2_040L, snapshot.estimatedWakeups)
    }

    @Test
    fun `a source that does not measure itself contributes no sensing half rather than zero`() {
        power.start(0L, SamplingTier.VIGILANT)

        val snapshot = power.snapshot(0L, null, 240L, null)

        assertNull(snapshot.batchDeliveries)
        assertNull(snapshot.estimatedWakeups)
        assertNull(snapshot.meanBatchSize)
        assertEquals(240L, snapshot.schedulerFirings)
    }

    @Test
    fun `the samples processed and dropped come from the engine's heartbeat`() {
        power.start(0L, SamplingTier.VIGILANT)
        val heartbeat = EngineEvent.Heartbeat(
            atNanos = HOUR_NANOS,
            state = EngineState.IDLE,
            samplesProcessed = 360_000L,
            droppedSamples = 7L,
        )

        val snapshot = power.snapshot(HOUR_NANOS, null, 0L, heartbeat)

        assertEquals(360_000L, snapshot.samplesProcessed)
        assertEquals(7L, snapshot.droppedSamples)
    }

    @Test
    fun `the batch sizes are carried through from the sensing meter`() {
        power.start(0L, SamplingTier.VIGILANT)
        val sensing = sensingDiagnostics(minBatchSize = 94, maxBatchSize = 106, meanBatchSize = 100f)

        val snapshot = power.snapshot(0L, sensing, 0L, null)

        assertEquals(94, snapshot.minBatchSize)
        assertEquals(106, snapshot.maxBatchSize)
        assertEquals(100f, snapshot.meanBatchSize!!, 1e-6f)
    }

    private companion object {
        const val DAY_ZERO = MutableWallClock.DAY_ZERO_MILLIS / MutableWallClock.MILLIS_PER_DAY
    }
}
