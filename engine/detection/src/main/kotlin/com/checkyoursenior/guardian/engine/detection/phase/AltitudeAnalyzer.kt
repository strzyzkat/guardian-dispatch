package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.HPA_PER_METRE
import com.checkyoursenior.guardian.common.Ewma
import com.checkyoursenior.guardian.common.ScalarRingBuffer
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import kotlin.math.abs

class AltitudeAnalyzer(
    private var config: EngineConfig,
    capacity: Int = DEFAULT_CAPACITY,
) {
    private val baseline = Ewma(DRIFT_BASELINE_TAU_NANOS)
    private val detrended = ScalarRingBuffer(capacity)

    private val smoothedTimes = LongArray(capacity)
    private val smoothedValues = FloatArray(capacity)

    fun reconfigure(config: EngineConfig) {
        this.config = config
    }

    fun update(timestampNanos: Long, pressureHpa: Float) {
        if (pressureHpa.isNaN() || pressureHpa.isInfinite()) return
        val drift = baseline.update(timestampNanos, pressureHpa)
        detrended.add(timestampNanos, pressureHpa - drift)
    }

    fun analyse(freefallStartNanos: Long, impactNanos: Long): AltitudeAnalysis {
        if (detrended.size == 0) return AltitudeAnalysis.UNMEASURABLE

        val pre = detrended.medianInWindow(
            freefallStartNanos - PRE_WINDOW_FAR_NANOS,
            freefallStartNanos - PRE_WINDOW_NEAR_NANOS,
        )
        val post = detrended.medianInWindow(
            impactNanos + POST_WINDOW_NEAR_NANOS,
            impactNanos + POST_WINDOW_FAR_NANOS,
        )
        if (pre.isNaN() || post.isNaN()) return AltitudeAnalysis.UNMEASURABLE

        val delta = post - pre
        val smoothedCount = buildSmoothedSeries(
            freefallStartNanos - PRE_WINDOW_FAR_NANOS,
            impactNanos + POST_WINDOW_FAR_NANOS,
        )

        return AltitudeAnalysis(
            pressureDeltaHpa = delta,
            altitudeDropM = delta / HPA_PER_METRE,
            pressureRateHpaPerS = maxRate(
                smoothedCount,
                impactNanos - RATE_WINDOW_BEFORE_NANOS,
                impactNanos + RATE_WINDOW_AFTER_NANOS,
            ),
            transitionLagNanos = transitionLag(smoothedCount, impactNanos),
        )
    }

    fun gate(analysis: AltitudeAnalysis): AltitudeGate {
        if (!analysis.isMeasurable) return AltitudeGate.NOT_EVALUATED

        val coTimed = analysis.transitionLagNanos != FeatureVectors.UNMEASURABLE_LONG &&
            abs(analysis.transitionLagNanos) <= config.maxPressureLagNanos
        val passes = analysis.pressureDeltaHpa >= config.minPressureDeltaHpa &&
            coTimed &&
            analysis.pressureRateHpaPerS >= config.minPressureRateHpaPerS
        return if (passes) AltitudeGate.PASSED else AltitudeGate.FAILED
    }

    private fun buildSmoothedSeries(from: Long, to: Long): Int {
        var n = 0
        for (i in 0 until detrended.size) {
            val t = detrended.timestampAt(i)
            if (t in from..to) {
                val median = detrended.medianInWindow(
                    t - SMOOTHING_HALF_WIDTH_NANOS,
                    t + SMOOTHING_HALF_WIDTH_NANOS,
                )
                if (!median.isNaN()) {
                    smoothedTimes[n] = t
                    smoothedValues[n] = median
                    n++
                }
            }
        }
        return n
    }

    private fun partnerIndex(i: Int): Int {
        var j = i - 1
        while (j >= 0 && smoothedTimes[i] - smoothedTimes[j] < DIFFERENTIATION_SPAN_NANOS) j--
        return j
    }

    private fun rateBetween(i: Int, j: Int): Float {
        val dtSeconds = (smoothedTimes[i] - smoothedTimes[j]).toDouble() / NANOS_PER_SECOND
        return ((smoothedValues[i] - smoothedValues[j]) / dtSeconds).toFloat()
    }

    private fun midpointOf(i: Int, j: Int): Long =
        smoothedTimes[j] + (smoothedTimes[i] - smoothedTimes[j]) / 2

    private fun maxRate(count: Int, from: Long, to: Long): Float {
        var max = Float.NaN
        for (i in 0 until count) {
            val j = partnerIndex(i)
            if (j >= 0 && midpointOf(i, j) in from..to) {
                val rate = abs(rateBetween(i, j))
                if (max.isNaN() || rate > max) max = rate
            }
        }
        return max
    }

    private fun transitionLag(count: Int, impactNanos: Long): Long {
        var max = Float.NEGATIVE_INFINITY
        var at = FeatureVectors.UNMEASURABLE_LONG
        for (i in 0 until count) {
            val j = partnerIndex(i)
            if (j >= 0) {
                val rate = abs(rateBetween(i, j))
                if (rate > max) {
                    max = rate
                    at = midpointOf(i, j)
                }
            }
        }
        return if (at == FeatureVectors.UNMEASURABLE_LONG) FeatureVectors.UNMEASURABLE_LONG else at - impactNanos
    }

    companion object {
        const val DRIFT_BASELINE_TAU_NANOS = 120_000_000_000L

        const val PRE_WINDOW_FAR_NANOS = 5_000_000_000L
        const val PRE_WINDOW_NEAR_NANOS = 1_000_000_000L

        const val POST_WINDOW_NEAR_NANOS = 2_000_000_000L
        const val POST_WINDOW_FAR_NANOS = 6_000_000_000L

        const val RATE_WINDOW_BEFORE_NANOS = 1_000_000_000L
        const val RATE_WINDOW_AFTER_NANOS = 2_000_000_000L

        const val SMOOTHING_HALF_WIDTH_NANOS = 200_000_000L

        const val DIFFERENTIATION_SPAN_NANOS = 400_000_000L

        const val NANOS_PER_SECOND = 1_000_000_000.0

        const val DEFAULT_CAPACITY = 300
    }
}

enum class AltitudeGate { PASSED, FAILED, NOT_EVALUATED }

data class AltitudeAnalysis(
    val pressureDeltaHpa: Float,
    val altitudeDropM: Float,
    val pressureRateHpaPerS: Float,
    val transitionLagNanos: Long,
) {
    val isMeasurable: Boolean get() = !pressureDeltaHpa.isNaN()

    companion object {
        val UNMEASURABLE = AltitudeAnalysis(
            pressureDeltaHpa = Float.NaN,
            altitudeDropM = Float.NaN,
            pressureRateHpaPerS = Float.NaN,
            transitionLagNanos = FeatureVectors.UNMEASURABLE_LONG,
        )
    }
}
