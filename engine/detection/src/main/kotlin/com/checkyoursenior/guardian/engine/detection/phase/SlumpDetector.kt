package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.guardian.common.GravityEstimator
import com.checkyoursenior.guardian.common.MathX
import kotlin.math.abs

class SlumpDetector(config: EngineConfig) {
    private var config: EngineConfig = config

    private var gravity = GravityEstimator(trackingTimeConstantNanos())

    private val slotNanos = LongArray(WINDOW_SLOTS + 1)
    private val slotX = FloatArray(WINDOW_SLOTS + 1)
    private val slotY = FloatArray(WINDOW_SLOTS + 1)
    private val slotZ = FloatArray(WINDOW_SLOTS + 1)
    private var head = 0
    private var stored = 0
    private var nextSlotNanos = UNSET

    private var lastSampleNanos = UNSET

    private var lastBandBreachNanos = UNSET

    private var suppressed = false

    private val oldestDirection = FloatArray(VECTOR_DIMENSIONS)
    private val currentDirection = FloatArray(VECTOR_DIMENSIONS)
    private val segmentStart = FloatArray(VECTOR_DIMENSIONS)
    private val segmentEnd = FloatArray(VECTOR_DIMENSIONS)

    fun reconfigure(config: EngineConfig) {
        this.config = config
        gravity = GravityEstimator(trackingTimeConstantNanos())
        reset()
    }

    fun reset() {
        head = 0
        stored = 0
        nextSlotNanos = UNSET
        lastSampleNanos = UNSET
        lastBandBreachNanos = UNSET
        suppressed = false
        gravity.reset()
    }

    fun onSample(timestampNanos: Long, svmG: Float, ax: Float, ay: Float, az: Float): SlumpEntry? {
        if (!config.slumpEntryEnabled) return null
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return null

        noteBand(timestampNanos, svmG)
        gravity.update(timestampNanos, ax, ay, az)
        if (!gravity.isInitialised) return null
        store(timestampNanos)

        return evaluate(timestampNanos)
    }

    private fun noteBand(timestampNanos: Long, svmG: Float) {
        val slotInterval = slotIntervalNanos()
        val gapped = lastSampleNanos != UNSET && timestampNanos - lastSampleNanos > slotInterval
        lastSampleNanos = timestampNanos

        if (svmG.isNaN() || abs(svmG - 1f) >= config.slumpSvmBandG || gapped) {
            lastBandBreachNanos = timestampNanos
        }
    }

    private fun store(timestampNanos: Long) {
        if (nextSlotNanos != UNSET && timestampNanos < nextSlotNanos) return

        slotNanos[head] = timestampNanos
        slotX[head] = gravity.x
        slotY[head] = gravity.y
        slotZ[head] = gravity.z
        head = if (head + 1 == slotNanos.size) 0 else head + 1
        if (stored < slotNanos.size) stored++

        val interval = slotIntervalNanos()
        nextSlotNanos += interval
        if (nextSlotNanos <= timestampNanos) nextSlotNanos = timestampNanos + interval
    }

    private fun evaluate(timestampNanos: Long): SlumpEntry? {
        if (stored < slotNanos.size) return null

        val startNanos = slotNanos[physical(0)]
        if (lastBandBreachNanos >= startNanos) return null

        read(0, oldestDirection)
        gravity.copyInto(currentDirection)

        val gate = config.slumpTiltRateDegPerS
        val rate = rateBetween(oldestDirection, startNanos, currentDirection, timestampNanos)
        val open = rate >= gate && isSustained(gate)

        if (!open) {
            suppressed = false
            return null
        }
        if (suppressed) return null

        suppressed = true
        return SlumpEntry(startNanos = startNanos, triggeredAtNanos = timestampNanos, tiltRateDegPerS = rate)
    }

    private fun isSustained(gate: Float): Boolean {
        val floor = gate * SUSTAIN_FLOOR_FRACTION
        val span = WINDOW_SLOTS / SUSTAIN_SEGMENTS
        for (segment in 0 until SUSTAIN_SEGMENTS) {
            val from = segment * span
            read(from, segmentStart)
            read(from + span, segmentEnd)
            val rate = rateBetween(
                segmentStart,
                slotNanos[physical(from)],
                segmentEnd,
                slotNanos[physical(from + span)],
            )
            if (rate < floor) return false
        }
        return true
    }

    private fun rateBetween(from: FloatArray, fromNanos: Long, to: FloatArray, toNanos: Long): Float {
        val elapsed = toNanos - fromNanos
        if (elapsed <= 0L) return 0f
        val degrees = MathX.angleBetweenDeg(from, to)
        if (degrees.isNaN()) return 0f
        return degrees / (elapsed.toDouble() / NANOS_PER_SECOND).toFloat()
    }

    private fun read(logicalIndex: Int, out: FloatArray) {
        val i = physical(logicalIndex)
        out[0] = slotX[i]
        out[1] = slotY[i]
        out[2] = slotZ[i]
    }

    private fun physical(logicalIndex: Int): Int {
        val p = head - stored + logicalIndex
        return if (p < 0) p + slotNanos.size else p
    }

    private fun slotIntervalNanos(): Long =
        (config.slumpMinDurationNanos / WINDOW_SLOTS).coerceAtLeast(1L)

    private fun trackingTimeConstantNanos(): Long =
        (config.slumpMinDurationNanos / TRACKING_TIME_CONSTANT_DIVISOR).coerceAtLeast(1L)

    private companion object {
        const val WINDOW_SLOTS = 12

        const val TRACKING_TIME_CONSTANT_DIVISOR = 12

        const val SUSTAIN_SEGMENTS = 4

        const val SUSTAIN_FLOOR_FRACTION = 0.5f

        const val VECTOR_DIMENSIONS = 3
        const val UNSET = Long.MIN_VALUE

        @Suppress("MagicNumber")
        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}

data class SlumpEntry(
    val startNanos: Long,
    val triggeredAtNanos: Long,
    val tiltRateDegPerS: Float,
)
