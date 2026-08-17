package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SensorChannel

class AchievedRateMeter(
    private val windowNanos: Long = DEFAULT_WINDOW_NANOS,
    private val maxSamples: Int = DEFAULT_MAX_SAMPLES,
) {
    private val windowStartNanos = LongArray(SensorChannel.entries.size) { UNSET }
    private val counts = IntArray(SensorChannel.entries.size)
    private val rates = FloatArray(SensorChannel.entries.size) { Float.NaN }

    fun record(channel: SensorChannel, timestampNanos: Long) {
        val i = channel.ordinal
        val start = windowStartNanos[i]
        if (start == UNSET) {
            windowStartNanos[i] = timestampNanos
            counts[i] = 1
            return
        }

        counts[i]++
        val span = timestampNanos - start
        if (counts[i] >= maxSamples || span >= windowNanos) {
            if (span > 0L) rates[i] = (counts[i] - 1) * NANOS_PER_SECOND / span
            windowStartNanos[i] = timestampNanos
            counts[i] = 1
        }
    }

    fun rateHz(channel: SensorChannel): Float = rates[channel.ordinal]

    fun reset() {
        windowStartNanos.fill(UNSET)
        counts.fill(0)
        rates.fill(Float.NaN)
    }

    companion object {
        private const val UNSET = Long.MIN_VALUE
        private const val NANOS_PER_SECOND = 1_000_000_000f

        const val DEFAULT_WINDOW_NANOS: Long = 5_000_000_000L
        const val DEFAULT_MAX_SAMPLES: Int = 64
    }
}
