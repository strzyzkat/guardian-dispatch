package com.checkyoursenior.guardian.emergency.siren

interface SirenPlayer {
    fun start(volume: Float)

    fun setVolume(volume: Float)

    fun stop()

    object None : SirenPlayer {
        override fun start(volume: Float) = Unit

        override fun setVolume(volume: Float) = Unit

        override fun stop() = Unit
    }
}

data class SirenConfig(
    val rampNanos: Long = DEFAULT_RAMP_NANOS,
    val stepNanos: Long = DEFAULT_STEP_NANOS,
    val startVolume: Float = DEFAULT_START_VOLUME,
    val maxVolume: Float = DEFAULT_MAX_VOLUME,
) {
    init {
        require(rampNanos >= 0) { "the ramp cannot run backwards, got $rampNanos ns" }
        require(stepNanos > 0) { "the ramp needs a positive step, got $stepNanos ns" }
        require(startVolume > 0f && startVolume <= 1f) {
            "a gain of zero has no decibel value and 1.0 is full scale, got $startVolume"
        }
        require(maxVolume > 0f && maxVolume <= 1f) { "a gain in 0..1, got $maxVolume" }
        require(startVolume <= maxVolume) {
            "the ramp rises: start $startVolume must not exceed max $maxVolume"
        }
    }

    fun volumeAt(elapsedNanos: Long): Float = when {
        elapsedNanos >= rampNanos -> maxVolume
        elapsedNanos <= 0L -> startVolume
        else -> {
            val fraction = elapsedNanos.toDouble() / rampNanos.toDouble()
            val gain = startVolume.toDouble() * Math.pow(maxVolume.toDouble() / startVolume, fraction)
            gain.toFloat().coerceIn(startVolume, maxVolume)
        }
    }

    val isInstant: Boolean get() = rampNanos == 0L || startVolume >= maxVolume

    @Suppress("MagicNumber")
    companion object {
        const val DEFAULT_RAMP_NANOS: Long = 3_000_000_000L

        const val DEFAULT_STEP_NANOS: Long = 100_000_000L

        const val DEFAULT_START_VOLUME: Float = 0.05f

        const val DEFAULT_MAX_VOLUME: Float = 1.0f
    }
}
