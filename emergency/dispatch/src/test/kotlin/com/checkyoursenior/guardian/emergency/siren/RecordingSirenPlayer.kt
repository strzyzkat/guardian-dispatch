package com.checkyoursenior.guardian.emergency.siren

internal class RecordingSirenPlayer : SirenPlayer {
    val volumes = mutableListOf<Float>()

    val log = mutableListOf<String>()

    val isSounding: Boolean get() = log.lastOrNull() == "start"

    val volume: Float get() = volumes.lastOrNull() ?: 0f

    override fun start(volume: Float) {
        log += "start"
        volumes += volume
    }

    override fun setVolume(volume: Float) {
        volumes += volume
    }

    override fun stop() {
        log += "stop"
    }
}
