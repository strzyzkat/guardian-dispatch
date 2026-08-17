package com.checkyoursenior.guardian.common

import kotlin.math.exp

class Ewma(private val timeConstantNanos: Long) {
    init {
        require(timeConstantNanos > 0) { "time constant must be positive, was $timeConstantNanos" }
    }

    var value: Float = Float.NaN
        private set

    val isInitialised: Boolean
        get() = !value.isNaN()

    private var lastTimestamp = Long.MIN_VALUE

    fun update(timestampNanos: Long, x: Float): Float {
        if (x.isNaN() || x.isInfinite()) return value

        if (!isInitialised) {
            value = x
            lastTimestamp = timestampNanos
            return value
        }

        val dt = timestampNanos - lastTimestamp
        lastTimestamp = timestampNanos
        if (dt <= 0L) return value

        val alpha = 1.0 - exp(-dt.toDouble() / timeConstantNanos.toDouble())
        value = (value + alpha * (x - value)).toFloat()
        return value
    }

    fun reset() {
        value = Float.NaN
        lastTimestamp = Long.MIN_VALUE
    }
}
