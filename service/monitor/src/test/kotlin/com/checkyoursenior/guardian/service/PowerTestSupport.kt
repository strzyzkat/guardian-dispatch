package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.model.power.TierHistogramRecord
import com.checkyoursenior.guardian.sensing.SensingDiagnostics

internal class FakeBatteryLevelReader(
    override var capacityPercent: Int = 80,
    override var isCharging: Boolean = false,
) : BatteryLevelReader

internal class FakeTierHistogramStore(
    var record: TierHistogramRecord = TierHistogramRecord(),
) : TierHistogramStore {
    var saves = 0
        private set

    var loads = 0
        private set

    override fun load(): TierHistogramRecord {
        loads++
        return record
    }

    override fun save(record: TierHistogramRecord) {
        saves++
        this.record = record
    }
}

internal class MutableWallClock(var millis: Long = DAY_ZERO_MILLIS) : WallClock {
    override fun nowMillis(): Long = millis

    fun advanceDays(days: Long) {
        millis += days * MILLIS_PER_DAY
    }

    companion object {
        const val MILLIS_PER_DAY = 86_400_000L

        const val DAY_ZERO_MILLIS = 1_700_000_000_000L
    }
}

internal fun sensingDiagnostics(
    tier: SamplingTier = SamplingTier.VIGILANT,
    samplesDelivered: Long = 0L,
    batchDeliveries: Long = 0L,
    minBatchSize: Int = 0,
    maxBatchSize: Int = 0,
    meanBatchSize: Float = 0f,
    batchingEnabled: Boolean = true,
    outOfOrderCount: Long = 0L,
    clockResyncCount: Long = 0L,
    clockOffsetNanos: Long = 0L,
    clockEstablished: Boolean = true,
    lastEscalationLatencyNanos: Long = -1L,
    p95EscalationLatencyNanos: Long = -1L,
    escalationsObserved: Long = 0L,
    escalationsNotObserved: Long = 0L,
): SensingDiagnostics = SensingDiagnostics(
    tier = tier,
    batchingEnabled = batchingEnabled,
    achievedRateHz = mapOf(SensorChannel.ACCELEROMETER to 100f),
    samplesDelivered = samplesDelivered,
    batchDeliveries = batchDeliveries,
    minBatchSize = minBatchSize,
    maxBatchSize = maxBatchSize,
    meanBatchSize = meanBatchSize,
    outOfOrderCount = outOfOrderCount,
    clockResyncCount = clockResyncCount,
    clockOffsetNanos = clockOffsetNanos,
    clockEstablished = clockEstablished,
    lastEscalationLatencyNanos = lastEscalationLatencyNanos,
    p95EscalationLatencyNanos = p95EscalationLatencyNanos,
    escalationsObserved = escalationsObserved,
    escalationsNotObserved = escalationsNotObserved,
)

internal const val MINUTE_NANOS = 60_000_000_000L
internal const val HOUR_NANOS = 3_600_000_000_000L
