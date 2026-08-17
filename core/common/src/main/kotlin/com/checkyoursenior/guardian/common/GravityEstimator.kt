package com.checkyoursenior.guardian.common

import kotlin.math.exp

class GravityEstimator(
    private val timeConstantNanos: Long = DEFAULT_TIME_CONSTANT_NANOS,
) {
    init {
        require(timeConstantNanos > 0) { "time constant must be positive" }
    }

    var x: Float = Float.NaN
        private set

    var y: Float = Float.NaN
        private set

    var z: Float = Float.NaN
        private set

    val isInitialised: Boolean
        get() = !x.isNaN()

    val magnitude: Float
        get() = if (isInitialised) MathX.norm(x, y, z) else Float.NaN

    private var lastTimestamp = Long.MIN_VALUE

    fun update(timestampNanos: Long, ax: Float, ay: Float, az: Float) {
        if (ax.isNaN() || ay.isNaN() || az.isNaN()) return
        if (ax.isInfinite() || ay.isInfinite() || az.isInfinite()) return

        if (!isInitialised) {
            x = ax
            y = ay
            z = az
            lastTimestamp = timestampNanos
            return
        }

        val dt = timestampNanos - lastTimestamp
        lastTimestamp = timestampNanos
        if (dt <= 0L) return

        val alpha = (1.0 - exp(-dt.toDouble() / timeConstantNanos.toDouble())).toFloat()
        x += alpha * (ax - x)
        y += alpha * (ay - y)
        z += alpha * (az - z)
    }

    fun copyInto(out: FloatArray) {
        out[0] = x
        out[1] = y
        out[2] = z
    }

    fun reset() {
        x = Float.NaN
        y = Float.NaN
        z = Float.NaN
        lastTimestamp = Long.MIN_VALUE
    }

    companion object {
        @Suppress("MagicNumber")
        const val DEFAULT_TIME_CONSTANT_NANOS: Long = 495_000_000L
    }
}
