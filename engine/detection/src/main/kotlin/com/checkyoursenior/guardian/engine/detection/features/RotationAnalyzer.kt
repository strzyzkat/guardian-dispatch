package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f

class RotationAnalyzer {
    private val firstHalf = AxisIntegral()
    private val secondHalf = AxisIntegral()

    fun analyse(gyro: RingBuffer3f?, fromNanos: Long, toNanos: Long): RotationAnalysis {
        if (gyro == null) return RotationAnalysis.UNMEASURABLE

        val total = integrate(gyro, fromNanos, toNanos, splitAtRadians = Double.MAX_VALUE)
        if (total.count < MIN_SAMPLES) return RotationAnalysis.UNMEASURABLE

        val totalRadians = firstHalf.radians
        val peakRate = total.peakRate
        integrate(gyro, fromNanos, toNanos, splitAtRadians = totalRadians / 2)

        return RotationAnalysis(
            peakAngularRateRadS = peakRate,
            totalRotationDeg = MathX.toDegrees(totalRadians.toFloat()),
            axisWanderDeg = wander(totalRadians),
        )
    }

    private fun integrate(gyro: RingBuffer3f, fromNanos: Long, toNanos: Long, splitAtRadians: Double): Pass {
        firstHalf.reset()
        secondHalf.reset()

        var peakRate = Float.NEGATIVE_INFINITY
        var previousT = UNSET
        var previousRate = 0f
        var count = 0

        gyro.forEachInWindow(fromNanos, toNanos) { t, x, y, z ->
            val rate = MathX.norm(x, y, z)
            if (!rate.isNaN()) {
                if (rate > peakRate) peakRate = rate
                if (previousT != UNSET) {
                    val dtSeconds = (t - previousT).toDouble() / NANOS_PER_SECOND
                    if (dtSeconds > 0.0) {
                        val meanRate = (rate + previousRate) / 2f
                        val half = if (firstHalf.radians < splitAtRadians) firstHalf else secondHalf
                        half.accumulate(meanRate.toDouble() * dtSeconds, x * dtSeconds, y * dtSeconds, z * dtSeconds)
                    }
                }
                previousT = t
                previousRate = rate
                count++
            }
        }
        return Pass(count, peakRate)
    }

    private fun wander(totalRadians: Double): Float {
        val minRadians = MathX.toRadians(MIN_AXIS_ROTATION_DEG).toDouble()
        if (totalRadians < 2 * minRadians) return Float.NaN
        if (firstHalf.radians < minRadians || secondHalf.radians < minRadians) return Float.NaN
        return MathX.angleBetweenDeg(firstHalf.axis(), secondHalf.axis())
    }

    private class Pass(val count: Int, val peakRate: Float)

    private class AxisIntegral {
        private val vector = FloatArray(VECTOR_DIMENSIONS)
        private var x = 0.0
        private var y = 0.0
        private var z = 0.0

        var radians = 0.0
            private set

        fun reset() {
            x = 0.0
            y = 0.0
            z = 0.0
            radians = 0.0
        }

        fun accumulate(radiansIncrement: Double, dx: Double, dy: Double, dz: Double) {
            radians += radiansIncrement
            x += dx
            y += dy
            z += dz
        }

        fun axis(): FloatArray {
            vector[0] = x.toFloat()
            vector[1] = y.toFloat()
            vector[2] = z.toFloat()
            return vector
        }
    }

    companion object {
        private const val VECTOR_DIMENSIONS = 3

        private const val MIN_SAMPLES = 2

        private const val MIN_AXIS_ROTATION_DEG = 1f

        private const val UNSET = Long.MIN_VALUE

        @Suppress("MagicNumber")
        private const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}

data class RotationAnalysis(
    val peakAngularRateRadS: Float,
    val totalRotationDeg: Float,
    val axisWanderDeg: Float,
) {
    val isMeasurable: Boolean get() = !peakAngularRateRadS.isNaN()

    companion object {
        val UNMEASURABLE = RotationAnalysis(
            peakAngularRateRadS = Float.NaN,
            totalRotationDeg = Float.NaN,
            axisWanderDeg = Float.NaN,
        )
    }
}
