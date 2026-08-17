package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.HPA_PER_METRE
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

@Suppress("TooManyFunctions")
class SignalBuilder(
    private val rateHz: Int,
    seed: Long,
    private val withGyroscope: Boolean,
    private val withBarometer: Boolean,
    private val pressureRateHz: Int,
    private val accelNoiseG: Float,
    startPressureHpa: Float,
    private val jitterNanos: Long,
) {
    private val random = Random(seed)
    private val samples = mutableListOf<ImuSample>()

    private val stepNanos: Long = 1_000_000_000L / rateHz
    private val pressureStepNanos: Long = if (pressureRateHz > 0) 1_000_000_000L / pressureRateHz else Long.MAX_VALUE

    private var nowNanos = 0L
    private var nextPressureNanos = 0L
    private var pressureHpa = startPressureHpa

    private var gx = 0f
    private var gy = 0f
    private var gz = 1f

    private var omegaX = 0f
    private var omegaY = 0f
    private var omegaZ = 0f

    val endNanos: Long get() = nowNanos

    fun rest(seconds: Double, noiseG: Float = accelNoiseG) {
        emit(seconds) { _ -> svmMultiplier(1f, noiseG) }
    }

    fun gait(seconds: Double, cadenceHz: Double = 1.8, amplitudeG: Float = 0.35f) {
        emit(seconds) { tSeconds ->
            val fundamental = sin(2 * PI * cadenceHz * tSeconds)
            val harmonic = 0.5 * sin(4 * PI * cadenceHz * tSeconds)
            svmMultiplier(1f + amplitudeG * (fundamental + harmonic).toFloat(), accelNoiseG)
        }
    }

    fun freefall(millis: Long, minG: Float) {
        val seconds = millis / 1_000.0
        emit(seconds) { tSeconds ->
            val phase = (tSeconds / seconds).coerceIn(0.0, 1.0)
            val shape = sin(PI * phase).toFloat()
            svmMultiplier(1f - (1f - minG) * shape, accelNoiseG)
        }
    }

    @Suppress("LongParameterList")
    fun impact(
        peakG: Float,
        pulseMillis: Long,
        reboundPeaks: Int = 0,
        reboundDecay: Float = 0.45f,
        ringingHz: Double = 0.0,
        ringingAmplitudeG: Float = 0f,
        saturateAtG: Float = DEFAULT_FULL_SCALE_G,
        tailMillis: Long = 600,
    ) {
        val sigmaSeconds = (pulseMillis / 1_000.0) / FWHM_PER_SIGMA
        val centreSeconds = 3 * sigmaSeconds
        val totalSeconds = centreSeconds + tailMillis / 1_000.0

        emit(totalSeconds) { tSeconds ->
            var svm = 1f
            val d = tSeconds - centreSeconds
            svm += (peakG - 1f) * exp(-(d * d) / (2 * sigmaSeconds * sigmaSeconds)).toFloat()

            for (n in 1..reboundPeaks) {
                val delay = centreSeconds + n * REBOUND_SPACING_SECONDS
                val dr = tSeconds - delay
                val amplitude = (peakG - 1f) * Math.pow(reboundDecay.toDouble(), n.toDouble()).toFloat()
                svm += amplitude * exp(-(dr * dr) / (2 * sigmaSeconds * sigmaSeconds)).toFloat()
            }

            if (ringingHz > 0 && ringingAmplitudeG > 0f) {
                val envelope = exp(-abs(d) / RINGING_DECAY_SECONDS).toFloat()
                svm += ringingAmplitudeG * envelope * sin(2 * PI * ringingHz * tSeconds).toFloat()
            }

            svmMultiplier(svm.coerceAtMost(saturateAtG), accelNoiseG)
        }
    }

    fun tilt(degrees: Float, overMillis: Long = 500, axis: Axis = Axis.X) {
        val seconds = overMillis / 1_000.0
        val totalRad = Math.toRadians(degrees.toDouble())
        setOmega(axis, (totalRad / seconds).toFloat())
        val startX = gx
        val startY = gy
        val startZ = gz
        emit(seconds) { tSeconds ->
            val fraction = (tSeconds / seconds).coerceIn(0.0, 1.0)
            rotateGravityFrom(startX, startY, startZ, totalRad * fraction, axis)
            svmMultiplier(1f, accelNoiseG)
        }
        setOmega(axis, 0f)
    }

    fun tumble(seconds: Double, peakRateRadS: Float = 11f) {
        emit(seconds) { tSeconds ->
            omegaX = peakRateRadS * sin(2 * PI * 3.1 * tSeconds).toFloat()
            omegaY = peakRateRadS * sin(2 * PI * 4.7 * tSeconds).toFloat()
            omegaZ = peakRateRadS * sin(2 * PI * 2.3 * tSeconds).toFloat()
            val ax = gx + 0.3f * sin(2 * PI * 3.1 * tSeconds).toFloat()
            val ay = gy + 0.3f * sin(2 * PI * 4.7 * tSeconds).toFloat()
            val az = gz + 0.3f * cos(2 * PI * 2.3 * tSeconds).toFloat()
            normaliseInto(ax, ay, az)
            svmMultiplier(1f, accelNoiseG)
        }
        omegaX = 0f
        omegaY = 0f
        omegaZ = 0f
    }

    fun pressureStep(hPa: Float, overMillis: Long = 700) {
        val seconds = overMillis / 1_000.0
        val start = pressureHpa
        emit(seconds) { tSeconds ->
            val fraction = (tSeconds / seconds).coerceIn(0.0, 1.0)
            pressureHpa = start + hPa * fraction.toFloat()
            svmMultiplier(1f, accelNoiseG)
        }
        pressureHpa = start + hPa
    }

    fun descend(metres: Float, overMillis: Long = 700) {
        pressureStep(metres * HPA_PER_METRE, overMillis)
    }

    fun still(
        seconds: Double,
        noiseG: Float = 0.004f,
        respirationG: Float = 0f,
        respirationHz: Double = 0.28,
    ) {
        emit(seconds) { tSeconds ->
            val breath = respirationG * sin(2 * PI * respirationHz * tSeconds).toFloat()
            svmMultiplier(1f + breath, noiseG)
        }
    }

    fun move(seconds: Double, amplitudeG: Float = 0.6f) {
        emit(seconds) { tSeconds ->
            svmMultiplier(1f + amplitudeG * sin(2 * PI * 1.1 * tSeconds).toFloat(), accelNoiseG)
        }
    }

    fun gap(millis: Long) {
        nowNanos += millis * 1_000_000L
        if (nextPressureNanos < nowNanos) {
            nextPressureNanos = nowNanos
        }
    }

    private inline fun emit(seconds: Double, svmOf: (Double) -> Unit) {
        val n = (seconds * rateHz).toInt()
        repeat(n) { i ->
            val tSeconds = i.toDouble() / rateHz
            svmOf(tSeconds)

            val t = nowNanos + jitter()
            samples += ImuSample(t, SensorChannel.ACCELEROMETER, scratch[0], scratch[1], scratch[2])

            if (withGyroscope) {
                samples += ImuSample(t, SensorChannel.GYROSCOPE, omegaX, omegaY, omegaZ)
            }
            if (withBarometer && nowNanos >= nextPressureNanos) {
                samples += ImuSample(nowNanos, SensorChannel.PRESSURE, pressureHpa)
                nextPressureNanos += pressureStepNanos
            }
            nowNanos += stepNanos
        }
    }

    private val scratch = FloatArray(3)

    private fun svmMultiplier(svmG: Float, noiseG: Float) {
        val m = svmG * GRAVITY
        scratch[0] = gx * m + noise(noiseG)
        scratch[1] = gy * m + noise(noiseG)
        scratch[2] = gz * m + noise(noiseG)
    }

    private fun noise(sigmaG: Float): Float =
        if (sigmaG <= 0f) 0f else (random.nextGaussian() * sigmaG * GRAVITY).toFloat()

    private fun jitter(): Long =
        if (jitterNanos <= 0L) 0L else ((random.nextDouble() * 2 - 1) * jitterNanos).toLong()

    private fun setOmega(axis: Axis, rate: Float) {
        when (axis) {
            Axis.X -> omegaX = rate
            Axis.Y -> omegaY = rate
            Axis.Z -> omegaZ = rate
        }
    }

    private fun rotateGravityFrom(x0: Float, y0: Float, z0: Float, radians: Double, axis: Axis) {
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        when (axis) {
            Axis.X -> normaliseInto(x0, y0 * c - z0 * s, y0 * s + z0 * c)
            Axis.Y -> normaliseInto(x0 * c + z0 * s, y0, -x0 * s + z0 * c)
            Axis.Z -> normaliseInto(x0 * c - y0 * s, x0 * s + y0 * c, z0)
        }
    }

    private fun normaliseInto(x: Float, y: Float, z: Float) {
        val n = kotlin.math.sqrt(x * x + y * y + z * z)
        if (n <= 0f) return
        gx = x / n
        gy = y / n
        gz = z / n
    }

    fun build(): List<ImuSample> = samples.toList()

    enum class Axis { X, Y, Z }

    companion object {
        private const val FWHM_PER_SIGMA = 2.3548200450309493

        private const val REBOUND_SPACING_SECONDS = 0.12
        private const val RINGING_DECAY_SECONDS = 0.02

        const val DEFAULT_FULL_SCALE_G = 16f
    }
}

@Suppress("LongParameterList")
fun signal(
    rateHz: Int = 200,
    seed: Long = 42,
    withGyroscope: Boolean = true,
    withBarometer: Boolean = true,
    pressureRateHz: Int = 5,
    accelNoiseG: Float = 0.004f,
    startPressureHpa: Float = 1013.25f,
    jitterNanos: Long = 0,
    block: SignalBuilder.() -> Unit,
): List<ImuSample> = SignalBuilder(
    rateHz = rateHz,
    seed = seed,
    withGyroscope = withGyroscope,
    withBarometer = withBarometer,
    pressureRateHz = pressureRateHz,
    accelNoiseG = accelNoiseG,
    startPressureHpa = startPressureHpa,
    jitterNanos = jitterNanos,
).apply(block).build()
