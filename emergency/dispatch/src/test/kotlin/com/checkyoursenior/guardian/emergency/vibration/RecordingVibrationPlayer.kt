package com.checkyoursenior.guardian.emergency.vibration

internal class RecordingVibrationPlayer : VibrationPlayer {
    val log = mutableListOf<String>()

    val patterns = mutableListOf<VibrationPattern>()

    val isVibrating: Boolean get() = log.lastOrNull() == "start"

    override fun start(pattern: VibrationPattern) {
        log += "start"
        patterns += pattern
    }

    override fun stop() {
        log += "stop"
    }
}
