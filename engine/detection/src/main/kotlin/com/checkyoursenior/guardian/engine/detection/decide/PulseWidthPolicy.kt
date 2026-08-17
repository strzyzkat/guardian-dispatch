package com.checkyoursenior.guardian.engine.detection.decide

@Suppress("MagicNumber")
internal object PulseWidthPolicy {
    const val FULL_RATE_HZ = 200f

    const val REDUCED_SCALE = 0.5f

    fun weightScale(achievedRateHz: Float): Float =
        if (achievedRateHz >= FULL_RATE_HZ) 1f else REDUCED_SCALE
}
