package com.checkyoursenior.guardian.common

import kotlin.math.cos

class Goertzel(val targetHz: Float, val sampleRateHz: Float) {
    init {
        require(targetHz > 0f) { "targetHz must be positive, was $targetHz" }
        require(sampleRateHz > 0f) { "sampleRateHz must be positive, was $sampleRateHz" }
    }

    val isResolvable: Boolean = targetHz < sampleRateHz / 2f

    private val coefficient: Double =
        2.0 * cos(2.0 * Math.PI * targetHz.toDouble() / sampleRateHz.toDouble())

    private var s1 = 0.0
    private var s2 = 0.0

    var count: Int = 0
        private set

    var totalEnergy: Double = 0.0
        private set

    fun add(x: Float) {
        if (x.isNaN() || x.isInfinite()) return
        val xd = x.toDouble()
        val s0 = xd + coefficient * s1 - s2
        s2 = s1
        s1 = s0
        count++
        totalEnergy += xd * xd
    }

    val magnitudeSquared: Double
        get() = if (count == 0) Double.NaN else s1 * s1 + s2 * s2 - coefficient * s1 * s2

    val normalisedEnergy: Double
        get() {
            if (count == 0 || totalEnergy <= 0.0) return Double.NaN
            return (2.0 * magnitudeSquared / (totalEnergy * count)).coerceIn(0.0, 1.0)
        }

    fun reset() {
        s1 = 0.0
        s2 = 0.0
        count = 0
        totalEnergy = 0.0
    }
}
