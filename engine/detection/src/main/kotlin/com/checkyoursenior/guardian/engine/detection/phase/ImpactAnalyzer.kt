package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.guardian.common.Goertzel
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import kotlin.math.abs

class ImpactAnalyzer(private var config: EngineConfig) {
    fun reconfigure(config: EngineConfig) {
        this.config = config
    }

    fun analyse(
        accel: RingBuffer3f,
        searchFromNanos: Long,
        spec: SensorSpec?,
        achievedRateHz: Float,
    ): ImpactAnalysis {
        val searchTo = searchFromNanos + config.impactSearchWindowNanos

        var peakG = Float.NEGATIVE_INFINITY
        var peakNanos = FeatureVectors.UNMEASURABLE_LONG
        accel.forEachInWindow(searchFromNanos, searchTo) { t, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN() && svm > peakG) {
                peakG = svm
                peakNanos = t
            }
        }

        if (peakNanos == FeatureVectors.UNMEASURABLE_LONG) return ImpactAnalysis.NONE

        val analysisTo = peakNanos + config.impactAnalysisWindowNanos
        return ImpactAnalysis(
            peakG = peakG,
            peakNanos = peakNanos,
            delayNanos = peakNanos - searchFromNanos,
            pulseWidthNanos = pulseWidth(accel, peakG, peakNanos, achievedRateHz),
            jerk = maxJerk(accel, searchFromNanos, analysisTo),
            saturatedSampleCount = saturatedCount(accel, searchFromNanos, analysisTo, spec),
            energy = energy(accel, searchFromNanos, analysisTo),
            reboundPeakCount = reboundPeaks(accel, peakNanos),
            highFrequencyRatio = highFrequencyRatio(accel, peakNanos, analysisTo, achievedRateHz),
        )
    }

    private fun pulseWidth(
        accel: RingBuffer3f,
        peakG: Float,
        peakNanos: Long,
        achievedRateHz: Float,
    ): Long {
        if (achievedRateHz < config.minRateForPulseWidthHz) return FeatureVectors.UNMEASURABLE_LONG
        val halfMaximum = 1f + (peakG - 1f) / 2f
        if (halfMaximum <= 1f) return FeatureVectors.UNMEASURABLE_LONG

        val from = peakNanos - config.impactAnalysisWindowNanos
        val to = peakNanos + config.impactAnalysisWindowNanos

        var firstAbove = FeatureVectors.UNMEASURABLE_LONG
        var lastAbove = FeatureVectors.UNMEASURABLE_LONG
        var runStart = FeatureVectors.UNMEASURABLE_LONG
        var runEnd = FeatureVectors.UNMEASURABLE_LONG
        var runContainsPeak = false

        accel.forEachInWindow(from, to) { t, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN() && svm >= halfMaximum) {
                if (runStart == FeatureVectors.UNMEASURABLE_LONG) runStart = t
                runEnd = t
                if (t == peakNanos) runContainsPeak = true
            } else {
                if (runContainsPeak) {
                    firstAbove = runStart
                    lastAbove = runEnd
                }
                runStart = FeatureVectors.UNMEASURABLE_LONG
                runEnd = FeatureVectors.UNMEASURABLE_LONG
                runContainsPeak = false
            }
        }
        if (runContainsPeak) {
            firstAbove = runStart
            lastAbove = runEnd
        }

        if (firstAbove == FeatureVectors.UNMEASURABLE_LONG) return FeatureVectors.UNMEASURABLE_LONG

        if (lastAbove == firstAbove) return FeatureVectors.UNMEASURABLE_LONG
        return lastAbove - firstAbove
    }

    private fun maxJerk(accel: RingBuffer3f, from: Long, to: Long): Float {
        var previousSvm = Float.NaN
        var previousT = FeatureVectors.UNMEASURABLE_LONG
        var maxJerk = Float.NaN

        accel.forEachInWindow(from, to) { t, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN() && previousT != FeatureVectors.UNMEASURABLE_LONG && t > previousT) {
                val dt = (t - previousT).toDouble() / NANOS_PER_SECOND
                val jerk = (abs(svm - previousSvm) / dt * GRAVITY).toFloat()
                if (maxJerk.isNaN() || jerk > maxJerk) maxJerk = jerk
            }
            if (!svm.isNaN()) {
                previousSvm = svm
                previousT = t
            }
        }
        return maxJerk
    }

    private fun saturatedCount(accel: RingBuffer3f, from: Long, to: Long, spec: SensorSpec?): Int {
        if (spec == null) return FeatureVectors.UNMEASURABLE_INT
        val limit = spec.maxRange - spec.resolution
        var count = 0
        accel.forEachInWindow(from, to) { _, x, y, z ->
            if (abs(x) >= limit || abs(y) >= limit || abs(z) >= limit) count++
        }
        return count
    }

    private fun energy(accel: RingBuffer3f, from: Long, to: Long): Float {
        var total = 0.0
        var previousT = FeatureVectors.UNMEASURABLE_LONG
        accel.forEachInWindow(from, to) { t, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN() && previousT != FeatureVectors.UNMEASURABLE_LONG && t > previousT) {
                val dt = (t - previousT).toDouble() / NANOS_PER_SECOND
                total += abs(svm - 1f) * dt
            }
            previousT = t
        }
        return if (previousT == FeatureVectors.UNMEASURABLE_LONG) Float.NaN else total.toFloat()
    }

    private fun reboundPeaks(accel: RingBuffer3f, peakNanos: Long): Int {
        val from = peakNanos + REBOUND_WINDOW_START_NANOS
        val to = peakNanos + REBOUND_WINDOW_END_NANOS

        var previous = Float.NaN
        var current = Float.NaN
        var currentT = FeatureVectors.UNMEASURABLE_LONG
        var hasCounted = false
        var lastCountedT = 0L
        var count = 0

        accel.forEachInWindow(from, to) { t, x, y, z ->
            val next = MathX.norm(x, y, z) / GRAVITY
            if (!current.isNaN() && !previous.isNaN() && !next.isNaN()) {
                val isLocalMaximum = current > REBOUND_THRESHOLD_G &&
                    current > previous &&
                    current >= next
                val farEnoughApart = !hasCounted || currentT - lastCountedT >= REBOUND_MIN_SPACING_NANOS
                if (isLocalMaximum && farEnoughApart) {
                    count++
                    hasCounted = true
                    lastCountedT = currentT
                }
            }
            previous = current
            current = next
            currentT = t
        }
        return count
    }

    private fun highFrequencyRatio(
        accel: RingBuffer3f,
        peakNanos: Long,
        to: Long,
        achievedRateHz: Float,
    ): Float {
        if (achievedRateHz < MIN_RATE_FOR_HIGH_FREQUENCY_HZ) return Float.NaN

        val low = Goertzel(HIGH_BAND_LOW_HZ, achievedRateHz)
        val high = Goertzel(HIGH_BAND_HIGH_HZ, achievedRateHz)
        if (!low.isResolvable || !high.isResolvable) return Float.NaN

        val from = peakNanos - config.impactAnalysisWindowNanos / 2
        accel.forEachInWindow(from, to) { _, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN()) {
                low.add(svm - 1f)
                high.add(svm - 1f)
            }
        }
        if (low.count == 0) return Float.NaN

        val lowEnergy = low.normalisedEnergy
        val highEnergy = high.normalisedEnergy
        if (lowEnergy.isNaN() || highEnergy.isNaN()) return Float.NaN
        return (lowEnergy + highEnergy).coerceIn(0.0, 1.0).toFloat()
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000.0

        const val REBOUND_THRESHOLD_G = 1.5f
        const val REBOUND_WINDOW_START_NANOS = 50_000_000L
        const val REBOUND_WINDOW_END_NANOS = 500_000_000L
        const val REBOUND_MIN_SPACING_NANOS = 30_000_000L

        const val HIGH_BAND_LOW_HZ = 25f
        const val HIGH_BAND_HIGH_HZ = 35f
        const val MIN_RATE_FOR_HIGH_FREQUENCY_HZ = 100f
    }
}

data class ImpactAnalysis(
    val peakG: Float,
    val peakNanos: Long,
    val delayNanos: Long,
    val pulseWidthNanos: Long,
    val jerk: Float,
    val saturatedSampleCount: Int,
    val energy: Float,
    val reboundPeakCount: Int,
    val highFrequencyRatio: Float,
) {
    val isFound: Boolean get() = peakNanos != FeatureVectors.UNMEASURABLE_LONG

    companion object {
        val NONE = ImpactAnalysis(
            peakG = Float.NaN,
            peakNanos = FeatureVectors.UNMEASURABLE_LONG,
            delayNanos = FeatureVectors.UNMEASURABLE_LONG,
            pulseWidthNanos = FeatureVectors.UNMEASURABLE_LONG,
            jerk = Float.NaN,
            saturatedSampleCount = FeatureVectors.UNMEASURABLE_INT,
            energy = Float.NaN,
            reboundPeakCount = FeatureVectors.UNMEASURABLE_INT,
            highFrequencyRatio = Float.NaN,
        )
    }
}
