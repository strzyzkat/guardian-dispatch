package com.checkyoursenior.guardian.common

import kotlin.math.acos
import kotlin.math.sqrt

object MathX {
    fun clamp(x: Float, lo: Float, hi: Float): Float = when {
        x.isNaN() -> Float.NaN
        x < lo -> lo
        x > hi -> hi
        else -> x
    }

    fun ramp(x: Float, lo: Float, hi: Float): Float {
        if (x.isNaN()) return Float.NaN
        val span = hi - lo
        if (span == 0f) return if (x >= hi) 1f else 0f
        return clamp((x - lo) / span, 0f, 1f)
    }

    fun ramp(x: Long, lo: Long, hi: Long): Float {
        val span = (hi - lo).toDouble()
        if (span == 0.0) return if (x >= hi) 1f else 0f
        return clamp(((x - lo).toDouble() / span).toFloat(), 0f, 1f)
    }

    fun ramp(x: Int, lo: Float, hi: Float): Float = ramp(x.toFloat(), lo, hi)

    fun toDegrees(radians: Float): Float = (radians * DEGREES_PER_RADIAN).toFloat()

    fun toRadians(degrees: Float): Float = (degrees / DEGREES_PER_RADIAN).toFloat()

    fun angleBetweenDeg(a: FloatArray, b: FloatArray): Float {
        val na = norm(a)
        val nb = norm(b)
        if (!(na > 0f) || !(nb > 0f)) return Float.NaN
        val dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val cos = clamp(dot / (na * nb), -1f, 1f)
        return toDegrees(acos(cos))
    }

    fun norm(v: FloatArray): Float = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])

    fun norm(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)

    private const val DEGREES_PER_RADIAN = 180.0 / Math.PI
}
