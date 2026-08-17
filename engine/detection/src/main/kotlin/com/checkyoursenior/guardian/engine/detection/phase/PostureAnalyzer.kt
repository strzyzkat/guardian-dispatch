package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f

class PostureAnalyzer {
    fun analyse(accel: RingBuffer3f, freefallStartNanos: Long, impactNanos: Long): Float {
        val pre = meanGravity(
            accel,
            freefallStartNanos - PRE_WINDOW_FAR_NANOS,
            freefallStartNanos - PRE_WINDOW_NEAR_NANOS,
        ) ?: return Float.NaN

        val post = meanGravity(
            accel,
            impactNanos + POST_WINDOW_NEAR_NANOS,
            impactNanos + POST_WINDOW_FAR_NANOS,
        ) ?: return Float.NaN

        return MathX.angleBetweenDeg(pre, post)
    }

    private fun meanGravity(accel: RingBuffer3f, from: Long, to: Long): FloatArray? {
        var sx = 0.0
        var sy = 0.0
        var sz = 0.0
        var n = 0
        accel.forEachInWindow(from, to) { _, x, y, z ->
            if (!x.isNaN() && !y.isNaN() && !z.isNaN()) {
                sx += x
                sy += y
                sz += z
                n++
            }
        }
        if (n == 0) return null

        val mean = floatArrayOf((sx / n).toFloat(), (sy / n).toFloat(), (sz / n).toFloat())
        val magnitudeG = MathX.norm(mean) / GRAVITY
        if (magnitudeG < MIN_PLAUSIBLE_GRAVITY_G || magnitudeG > MAX_PLAUSIBLE_GRAVITY_G) return null
        return mean
    }

    private companion object {
        const val PRE_WINDOW_FAR_NANOS = 3_000_000_000L
        const val PRE_WINDOW_NEAR_NANOS = 1_000_000_000L

        const val POST_WINDOW_NEAR_NANOS = 1_000_000_000L
        const val POST_WINDOW_FAR_NANOS = 3_000_000_000L

        const val MIN_PLAUSIBLE_GRAVITY_G = 0.75f
        const val MAX_PLAUSIBLE_GRAVITY_G = 1.35f
    }
}
