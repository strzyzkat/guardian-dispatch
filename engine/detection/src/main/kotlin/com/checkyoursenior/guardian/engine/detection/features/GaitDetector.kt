package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.guardian.common.Autocorrelation
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f
import kotlin.math.sqrt

class GaitDetector(
    private val analysisRateHz: Float = ANALYSIS_RATE_HZ,
    private val windowNanos: Long = WINDOW_NANOS,
    private val maxStepHz: Float = MAX_STEP_HZ,
    private val probeCeilingHz: Float = PROBE_CEILING_HZ,
) {
    private val binNanos: Long = (NANOS_PER_SECOND / analysisRateHz).toLong()
    private val binCount: Int = (windowNanos / binNanos).toInt()

    private val grid = FloatArray(binCount)
    private val sums = DoubleArray(binCount)
    private val counts = IntArray(binCount)

    fun analyse(accel: RingBuffer3f, episodeStartNanos: Long): GaitAnalysis {
        val from = episodeStartNanos - windowNanos
        val populated = resample(accel, from)
        if (populated < binCount * MIN_COVERAGE) return GaitAnalysis.UNMEASURABLE

        val amplitudeG = rootMeanSquare(populated)
        val period = Autocorrelation.dominantPeriod(
            samples = grid,
            count = binCount,
            sampleRateHz = analysisRateHz,
            minHz = GAIT_MIN_HZ,
            maxHz = GAIT_MAX_HZ,
        )
        if (!period.isMeasurable) return GaitAnalysis.UNMEASURABLE

        val fundamentalHz = fundamentalBehind(period.frequencyHz, period.correlation)

        return GaitAnalysis(
            detected = period.correlation >= MIN_CORRELATION &&
                amplitudeG >= MIN_AMPLITUDE_G &&
                fundamentalHz <= maxStepHz,
            cadenceHz = period.frequencyHz,
            correlation = period.correlation,
            amplitudeG = amplitudeG,
            fundamentalHz = fundamentalHz,
        )
    }

    private fun fundamentalBehind(detectedHz: Float, detectedCorrelation: Float): Float {
        if (detectedHz.isNaN() || detectedCorrelation.isNaN()) return detectedHz
        var fundamental = detectedHz
        for (multiple in 2..MAX_HARMONIC_PROBED) {
            val candidateHz = detectedHz * multiple
            if (candidateHz > probeCeilingHz) break
            val correlation = Autocorrelation.correlationAt(
                samples = grid,
                count = binCount,
                sampleRateHz = analysisRateHz,
                frequencyHz = candidateHz,
            )
            if (!correlation.isNaN() && correlation >= detectedCorrelation * HARMONIC_MATCH_RATIO) {
                fundamental = candidateHz
            }
        }
        return fundamental
    }

    private fun resample(accel: RingBuffer3f, from: Long): Int {
        for (i in 0 until binCount) {
            sums[i] = 0.0
            counts[i] = 0
        }

        accel.forEachInWindow(from, from + windowNanos) { t, x, y, z ->
            val svm = MathX.norm(x, y, z) / GRAVITY
            if (!svm.isNaN()) {
                val bin = ((t - from) / binNanos).toInt()
                if (bin in 0 until binCount) {
                    sums[bin] += (svm - 1f)
                    counts[bin]++
                }
            }
        }

        var populated = 0
        for (i in 0 until binCount) {
            if (counts[i] > 0) {
                grid[i] = (sums[i] / counts[i]).toFloat()
                populated++
            } else {
                grid[i] = Float.NaN
            }
        }
        return populated
    }

    private fun rootMeanSquare(populated: Int): Float {
        var acc = 0.0
        for (i in 0 until binCount) {
            val v = grid[i]
            if (!v.isNaN()) acc += v.toDouble() * v
        }
        return sqrt(acc / populated).toFloat()
    }

    companion object {
        const val WINDOW_NANOS = 10_000_000_000L

        const val ANALYSIS_RATE_HZ = 50f

        const val GAIT_MIN_HZ = 1.2f
        const val GAIT_MAX_HZ = 3.0f

        const val MIN_CORRELATION = 0.35f

        const val MIN_AMPLITUDE_G = 0.03f

        const val MIN_COVERAGE = 0.6f

        const val MAX_STEP_HZ = 4.0f

        const val PROBE_CEILING_HZ = 12.0f

        const val MAX_HARMONIC_PROBED = 4

        const val HARMONIC_MATCH_RATIO = 0.85f

        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}

data class GaitAnalysis(
    val detected: Boolean,
    val cadenceHz: Float,
    val correlation: Float,
    val amplitudeG: Float,
    val fundamentalHz: Float = Float.NaN,
) {
    val isMeasurable: Boolean get() = !cadenceHz.isNaN()

    companion object {
        val UNMEASURABLE = GaitAnalysis(
            detected = false,
            cadenceHz = Float.NaN,
            correlation = Float.NaN,
            amplitudeG = Float.NaN,
            fundamentalHz = Float.NaN,
        )
    }
}
