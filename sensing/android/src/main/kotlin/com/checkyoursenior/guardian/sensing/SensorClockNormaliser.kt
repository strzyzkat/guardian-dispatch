package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SensorChannel
import kotlin.math.abs

class SensorClockNormaliser(
    private val epochNanos: Long = DEFAULT_EPOCH_NANOS,
    private val resyncThresholdNanos: Long = DEFAULT_RESYNC_THRESHOLD_NANOS,
) {
    var outOfOrderCount: Long = 0L
        private set

    var clockResyncCount: Long = 0L
        private set

    var offsetNanos: Long = 0L
        private set

    var clockEstablished: Boolean = false
        private set
    private var epochMinOffsetNanos = Long.MAX_VALUE
    private var epochEndsAtNanos = 0L
    private val lastEmittedNanos = LongArray(SensorChannel.entries.size) { UNSET }

    fun normalise(
        channel: SensorChannel,
        sensorTimestampNanos: Long,
        referenceNowNanos: Long,
    ): Long {
        trackOffset(sensorTimestampNanos, referenceNowNanos)

        val normalised = sensorTimestampNanos + offsetNanos
        val index = channel.ordinal
        val previous = lastEmittedNanos[index]
        return if (previous != UNSET && normalised < previous) {
            outOfOrderCount++
            previous
        } else {
            lastEmittedNanos[index] = normalised
            normalised
        }
    }

    fun reset() {
        clockEstablished = false
        offsetNanos = 0L
        epochMinOffsetNanos = Long.MAX_VALUE
        epochEndsAtNanos = 0L
        lastEmittedNanos.fill(UNSET)
        outOfOrderCount = 0L
        clockResyncCount = 0L
    }

    private fun trackOffset(sensorTimestampNanos: Long, referenceNowNanos: Long) {
        val observed = referenceNowNanos - sensorTimestampNanos
        if (!clockEstablished) {
            clockEstablished = true
            offsetNanos = observed
            epochMinOffsetNanos = observed
            epochEndsAtNanos = referenceNowNanos + epochNanos
            return
        }

        if (observed < epochMinOffsetNanos) epochMinOffsetNanos = observed

        if (referenceNowNanos >= epochEndsAtNanos) {
            if (abs(epochMinOffsetNanos - offsetNanos) > resyncThresholdNanos) {
                offsetNanos = epochMinOffsetNanos
                clockResyncCount++
            }
            epochMinOffsetNanos = Long.MAX_VALUE
            epochEndsAtNanos = referenceNowNanos + epochNanos
        }
    }

    companion object {
        private const val UNSET = Long.MIN_VALUE

        const val DEFAULT_EPOCH_NANOS: Long = 60_000_000_000L

        const val DEFAULT_RESYNC_THRESHOLD_NANOS: Long = 2_000_000_000L
    }
}
