package com.checkyoursenior.guardian.common

import kotlin.math.sqrt

class RunningStats {
    var count: Long = 0
        private set

    var rejectedCount: Long = 0
        private set

    val mean: Double
        get() = if (count == 0L) Double.NaN else runningMean

    private var runningMean: Double = 0.0

    private var m2: Double = 0.0

    val variance: Double
        get() = if (count == 0L) Double.NaN else m2 / count

    val sampleVariance: Double
        get() = if (count < 2L) Double.NaN else m2 / (count - 1)

    val standardDeviation: Double
        get() = sqrt(variance)

    fun add(x: Float): Unit = add(x.toDouble())

    fun add(x: Double) {
        if (x.isNaN() || x.isInfinite()) {
            rejectedCount++
            return
        }
        count++
        val delta = x - runningMean
        runningMean += delta / count
        m2 += delta * (x - runningMean)
    }

    fun reset() {
        count = 0
        rejectedCount = 0
        runningMean = 0.0
        m2 = 0.0
    }
}
