package com.checkyoursenior.guardian.sensing

import kotlin.math.ceil

class EscalationLatencyLog(private val capacity: Int = DEFAULT_CAPACITY) {
    private val latenciesNanos = LongArray(capacity)
    private var filled = 0
    private var next = 0

    var observed: Long = 0L
        private set

    var unobserved: Long = 0L
        private set

    var lastNanos: Long = UNMEASURED
        private set

    fun record(latencyNanos: Long) {
        latenciesNanos[next] = latencyNanos
        next = (next + 1) % capacity
        if (filled < capacity) filled++
        observed++
        lastNanos = latencyNanos
    }

    fun recordUnobserved() {
        unobserved++
    }

    fun percentile(fraction: Float): Long {
        if (filled == 0) return UNMEASURED
        val sorted = latenciesNanos.copyOf(filled).apply { sort() }
        val rank = ceil(fraction * filled).toInt().coerceIn(1, filled)
        return sorted[rank - 1]
    }

    fun reset() {
        latenciesNanos.fill(0L)
        filled = 0
        next = 0
        observed = 0L
        unobserved = 0L
        lastNanos = UNMEASURED
    }

    companion object {
        const val UNMEASURED: Long = -1L

        const val DEFAULT_CAPACITY: Int = 64
    }
}
