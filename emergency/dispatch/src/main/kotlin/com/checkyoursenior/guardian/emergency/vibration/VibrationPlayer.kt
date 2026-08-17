package com.checkyoursenior.guardian.emergency.vibration

interface VibrationPlayer {
    fun start(pattern: VibrationPattern)

    fun stop()

    object None : VibrationPlayer {
        override fun start(pattern: VibrationPattern) = Unit

        override fun stop() = Unit
    }
}
