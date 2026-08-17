package com.checkyoursenior.guardian.common

object Autocorrelation {
    fun dominantPeriod(
        samples: FloatArray,
        count: Int,
        sampleRateHz: Float,
        minHz: Float,
        maxHz: Float,
    ): Result {
        require(minHz > 0f && maxHz > minHz) { "invalid band $minHz..$maxHz Hz" }
        if (sampleRateHz <= 0f || count <= 0) return Result.UNMEASURABLE

        val minLag = (sampleRateHz / maxHz).toInt().coerceAtLeast(1)
        val maxLag = (sampleRateHz / minHz).toInt()
        if (maxLag < minLag || count < 2 * maxLag) return Result.UNMEASURABLE

        val usable = countUsable(samples, count)
        if (usable < 2 * maxLag) return Result.UNMEASURABLE

        val mean = meanOfUsable(samples, count, usable)
        val energy = energyAbout(samples, count, mean)
        if (energy <= 0.0) return Result.UNMEASURABLE

        return strongestLag(
            samples = samples,
            count = count,
            mean = mean,
            energy = energy,
            usable = usable,
            minLag = minLag,
            maxLag = maxLag,
            sampleRateHz = sampleRateHz,
        )
    }

    fun correlationAt(
        samples: FloatArray,
        count: Int,
        sampleRateHz: Float,
        frequencyHz: Float,
    ): Float {
        if (sampleRateHz <= 0f || count <= 0) return Float.NaN
        if (!frequencyHz.isFinite() || frequencyHz <= 0f) return Float.NaN
        val lag = (sampleRateHz / frequencyHz).toInt()
        if (lag < 1) return Float.NaN

        val usable = countUsable(samples, count)
        if (usable < 2 * lag) return Float.NaN

        val mean = meanOfUsable(samples, count, usable)
        val energy = energyAbout(samples, count, mean)
        if (energy <= 0.0) return Float.NaN

        return correlationAtLag(samples, count, mean, energy, usable, lag)
            ?.coerceIn(-1.0, 1.0)
            ?.toFloat()
            ?: Float.NaN
    }

    private fun isUsable(x: Float): Boolean = !x.isNaN() && !x.isInfinite()

    private fun countUsable(samples: FloatArray, count: Int): Int {
        var n = 0
        for (i in 0 until count) {
            if (isUsable(samples[i])) n++
        }
        return n
    }

    private fun meanOfUsable(samples: FloatArray, count: Int, usable: Int): Double {
        var sum = 0.0
        for (i in 0 until count) {
            if (isUsable(samples[i])) sum += samples[i]
        }
        return sum / usable
    }

    private fun energyAbout(samples: FloatArray, count: Int, mean: Double): Double {
        var energy = 0.0
        for (i in 0 until count) {
            if (isUsable(samples[i])) {
                val d = samples[i] - mean
                energy += d * d
            }
        }
        return energy
    }

    @Suppress("LongParameterList")
    private fun strongestLag(
        samples: FloatArray,
        count: Int,
        mean: Double,
        energy: Double,
        usable: Int,
        minLag: Int,
        maxLag: Int,
        sampleRateHz: Float,
    ): Result {
        var bestLag = -1
        var bestCorrelation = Double.NEGATIVE_INFINITY

        for (lag in minLag..maxLag) {
            val normalised = correlationAtLag(samples, count, mean, energy, usable, lag) ?: continue
            if (normalised > bestCorrelation) {
                bestCorrelation = normalised
                bestLag = lag
            }
        }

        if (bestLag < 0) return Result.UNMEASURABLE
        return Result(
            frequencyHz = sampleRateHz / bestLag,
            correlation = bestCorrelation.coerceIn(-1.0, 1.0).toFloat(),
        )
    }

    @Suppress("LongParameterList")
    private fun correlationAtLag(
        samples: FloatArray,
        count: Int,
        mean: Double,
        energy: Double,
        usable: Int,
        lag: Int,
    ): Double? {
        var acc = 0.0
        var overlap = 0
        for (i in 0 until count - lag) {
            val a = samples[i]
            val b = samples[i + lag]
            if (isUsable(a) && isUsable(b)) {
                acc += (a - mean) * (b - mean)
                overlap++
            }
        }
        if (overlap == 0) return null
        return acc / (energy * overlap / usable.toDouble())
    }

    data class Result(val frequencyHz: Float, val correlation: Float) {
        val isMeasurable: Boolean get() = !frequencyHz.isNaN()

        companion object {
            val UNMEASURABLE = Result(Float.NaN, Float.NaN)
        }
    }
}
