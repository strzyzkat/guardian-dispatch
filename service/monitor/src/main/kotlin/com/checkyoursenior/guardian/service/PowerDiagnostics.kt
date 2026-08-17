package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.model.power.TierHistogram
import com.checkyoursenior.guardian.sensing.SensingDiagnostics

class PowerDiagnostics(
    private val battery: BatteryLevelReader,
    private val store: TierHistogramStore,
    private val wallClock: WallClock,
) {
    private var histogram: TierHistogram = TierHistogram()

    private var currentTier: SamplingTier? = null
    private var tierSinceNanos = 0L
    private var lastFlushNanos = 0L

    private var lastBatterySampleNanos = UNSET
    private val batterySamples = ArrayDeque<BatterySample>()

    fun start(nowNanos: Long, tier: SamplingTier) {
        histogram = TierHistogram.from(store.load())
        currentTier = tier
        tierSinceNanos = nowNanos
        lastFlushNanos = nowNanos
    }

    fun onTier(nowNanos: Long, tier: SamplingTier) {
        val open = currentTier ?: return
        accrue(nowNanos, open)
        currentTier = tier
    }

    fun onTick(nowNanos: Long) {
        val open = currentTier ?: return
        if (nowNanos - lastFlushNanos >= ACCOUNTING_PERIOD_NANOS) {
            accrue(nowNanos, open)
            lastFlushNanos = nowNanos
            store.save(histogram.toRecord())
        }
        maybeSampleBattery(nowNanos)
    }

    fun stop(nowNanos: Long) {
        val open = currentTier ?: return
        accrue(nowNanos, open)
        store.save(histogram.toRecord())
        currentTier = null
        batterySamples.clear()
        lastBatterySampleNanos = UNSET
    }

    fun snapshot(
        nowNanos: Long,
        sensing: SensingDiagnostics?,
        schedulerFirings: Long,
        heartbeat: EngineEvent.Heartbeat?,
    ): PowerSnapshot {
        val live = TierHistogram.from(histogram.toRecord())
        val tier = currentTier
        if (tier != null && nowNanos > tierSinceNanos) {
            live.record(dayIndex(), tier, nowNanos - tierSinceNanos)
        }
        return PowerSnapshot(
            tierNanos = SamplingTier.entries.associateWith { live.nanosIn(it) },
            windowDays = live.days.size,
            samplesProcessed = heartbeat?.samplesProcessed ?: 0L,
            droppedSamples = heartbeat?.droppedSamples ?: 0L,
            batchDeliveries = sensing?.batchDeliveries,
            schedulerFirings = schedulerFirings,
            minBatchSize = sensing?.minBatchSize,
            maxBatchSize = sensing?.maxBatchSize,
            meanBatchSize = sensing?.meanBatchSize,
            batteryDrainPercentPerHour = drainPercentPerHour(),
            batterySampleCount = batterySamples.size,
        )
    }

    private fun accrue(nowNanos: Long, tier: SamplingTier) {
        val elapsed = nowNanos - tierSinceNanos
        if (elapsed > 0) histogram.record(dayIndex(), tier, elapsed)
        tierSinceNanos = nowNanos
    }

    private fun maybeSampleBattery(nowNanos: Long) {
        if (battery.isCharging) {
            batterySamples.clear()
            lastBatterySampleNanos = UNSET
            return
        }
        if (lastBatterySampleNanos != UNSET &&
            nowNanos - lastBatterySampleNanos < BATTERY_SAMPLE_PERIOD_NANOS
        ) {
            return
        }
        lastBatterySampleNanos = nowNanos
        val percent = battery.capacityPercent
        if (percent == BatteryLevelReader.UNKNOWN) return
        batterySamples.addLast(BatterySample(nowNanos, percent))
        while (batterySamples.size > 1 &&
            nowNanos - batterySamples.first().atNanos > BATTERY_WINDOW_NANOS
        ) {
            batterySamples.removeFirst()
        }
    }

    internal fun drainPercentPerHour(): Double {
        val oldest = batterySamples.firstOrNull() ?: return Double.NaN
        val newest = batterySamples.last()
        val hours = (newest.atNanos - oldest.atNanos).toDouble() / NANOS_PER_HOUR
        if (hours <= 0.0) return Double.NaN
        return (oldest.percent - newest.percent) / hours
    }

    private fun dayIndex(): Long = Math.floorDiv(wallClock.nowMillis(), MILLIS_PER_DAY)

    private data class BatterySample(val atNanos: Long, val percent: Int)

    private companion object {
        const val UNSET = -1L

        const val ACCOUNTING_PERIOD_NANOS = 900_000_000_000L

        const val BATTERY_SAMPLE_PERIOD_NANOS = 900_000_000_000L

        const val BATTERY_WINDOW_NANOS = 21_600_000_000_000L

        const val NANOS_PER_HOUR = 3_600_000_000_000.0
        const val MILLIS_PER_DAY = 86_400_000L
    }
}

data class PowerSnapshot(
    val tierNanos: Map<SamplingTier, Long>,
    val windowDays: Int,
    val samplesProcessed: Long,
    val droppedSamples: Long,
    val batchDeliveries: Long?,
    val schedulerFirings: Long,
    val minBatchSize: Int?,
    val maxBatchSize: Int?,
    val meanBatchSize: Float?,
    val batteryDrainPercentPerHour: Double,
    val batterySampleCount: Int,
) {
    val estimatedWakeups: Long? get() = batchDeliveries?.plus(schedulerFirings)
}
