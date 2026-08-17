package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.guardian.common.Goertzel
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.common.RunningStats
import kotlin.math.abs

class ImmobilityWatcher(private var config: EngineConfig) {
    private val activity = RunningStats()
    private val respiration = RunningStats()

    private var startNanos = 0L
    private var stillCount = 0
    private var totalCount = 0

    private var gyroCursor = 0

    val windowEndNanos: Long get() = startNanos + config.immobilityWindowNanos

    fun reconfigure(config: EngineConfig) {
        this.config = config
    }

    fun begin(startNanos: Long) {
        this.startNanos = startNanos
    }

    fun evaluate(accel: RingBuffer3f, gyro: RingBuffer3f?, nowNanos: Long): ImmobilityAnalysis {
        val end = windowEndNanos
        val horizon = minOf(nowNanos, end, accel.newestTimestampNanos)
        val to = if (horizon < startNanos) startNanos else horizon
        val elapsedNanos = to - startNanos

        scan(accel, gyro, to)

        val ratio = if (totalCount == 0) Float.NaN else stillCount.toFloat() / totalCount
        val unreachable = !ratio.isNaN() &&
            bestAchievableRatio(ratio, elapsedNanos) < config.immobilityRequiredRatio
        val outcome = when {
            unreachable -> ImmobilityOutcome.RECOVERED_MOVEMENT
            nowNanos >= end && accel.newestTimestampNanos >= end -> ImmobilityOutcome.COMPLETE
            else -> ImmobilityOutcome.WATCHING
        }

        return ImmobilityAnalysis(
            outcome = outcome,
            immobilityRatio = ratio,
            postImpactActivityG = activity.mean.toFloat(),
            respirationBandEnergy = if (outcome == ImmobilityOutcome.WATCHING) {
                Float.NaN
            } else {
                respirationBandEnergy(accel, to)
            },
            elapsedNanos = elapsedNanos,
        )
    }

    private fun scan(accel: RingBuffer3f, gyro: RingBuffer3f?, to: Long) {
        stillCount = 0
        totalCount = 0
        gyroCursor = 0
        activity.reset()

        val band = config.immobilityAccelBandG
        accel.forEachInWindow(startNanos, to) { t, x, y, z ->
            val deviation = abs(MathX.norm(x, y, z) / GRAVITY - 1f)
            if (!deviation.isNaN()) {
                activity.add(deviation)
                totalCount++
                if (deviation < band && !rotating(gyro, t)) stillCount++
            }
        }
    }

    private fun rotating(gyro: RingBuffer3f?, t: Long): Boolean {
        if (gyro == null || gyro.size == 0) return false
        while (gyroCursor + 1 < gyro.size && gyro.timestampAt(gyroCursor + 1) <= t) gyroCursor++

        val at = gyro.timestampAt(gyroCursor)
        if (at > t || t - at > GYRO_PAIRING_TOLERANCE_NANOS) return false

        val rate = MathX.norm(gyro.v0At(gyroCursor), gyro.v1At(gyroCursor), gyro.v2At(gyroCursor))
        return !rate.isNaN() && rate >= config.immobilityGyroLimitRadS
    }

    private fun bestAchievableRatio(ratio: Float, elapsedNanos: Long): Float {
        val window = config.immobilityWindowNanos
        if (elapsedNanos >= window || window <= 0L) return ratio
        val elapsed = elapsedNanos.toDouble()
        return ((ratio * elapsed + (window - elapsedNanos)) / window).toFloat()
    }

    private fun respirationBandEnergy(accel: RingBuffer3f, to: Long): Float {
        val from = maxOf(startNanos, to - RESPIRATION_SPAN_NANOS)
        val spanSeconds = (to - from) / NANOS_PER_SECOND
        if (to - from < MIN_RESPIRATION_SPAN_NANOS) return Float.NaN

        respiration.reset()
        accel.forEachInWindow(from, to) { _, x, y, z ->
            respiration.add(MathX.norm(x, y, z) / GRAVITY - 1f)
        }
        val achievedRateHz = respiration.count / spanSeconds
        if (achievedRateHz < MIN_RESPIRATION_RATE_HZ) return Float.NaN

        val mean = respiration.mean.toFloat()
        val lowBin = Goertzel(RESPIRATION_LOW_HZ, achievedRateHz.toFloat())
        val highBin = Goertzel(RESPIRATION_HIGH_HZ, achievedRateHz.toFloat())
        accel.forEachInWindow(from, to) { _, x, y, z ->
            val deviation = MathX.norm(x, y, z) / GRAVITY - 1f - mean
            lowBin.add(deviation)
            highBin.add(deviation)
        }

        val energy = lowBin.normalisedEnergy + highBin.normalisedEnergy
        return if (energy.isNaN()) Float.NaN else energy.coerceAtMost(1.0).toFloat()
    }

    companion object {
        const val RESPIRATION_SPAN_NANOS = 12_000_000_000L

        const val MIN_RESPIRATION_SPAN_NANOS = 8_000_000_000L

        const val MIN_RESPIRATION_RATE_HZ = 25.0

        const val RESPIRATION_LOW_HZ = 0.25f
        const val RESPIRATION_HIGH_HZ = 0.35f

        const val GYRO_PAIRING_TOLERANCE_NANOS = 50_000_000L

        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}

enum class ImmobilityOutcome {
    WATCHING,

    RECOVERED_MOVEMENT,

    COMPLETE,
}

data class ImmobilityAnalysis(
    val outcome: ImmobilityOutcome,
    val immobilityRatio: Float,
    val postImpactActivityG: Float,
    val respirationBandEnergy: Float,
    val elapsedNanos: Long,
)
