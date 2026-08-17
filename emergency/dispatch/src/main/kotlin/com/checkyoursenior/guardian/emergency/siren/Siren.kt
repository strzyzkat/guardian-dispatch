package com.checkyoursenior.guardian.emergency.siren

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource

class Siren(
    private val player: SirenPlayer,
    private val scheduler: Scheduler,
    private val timeSource: TimeSource,
    private val configSource: () -> SirenConfig = { SirenConfig() },
) {
    private var config: SirenConfig = configSource()

    private var rampTask: Cancellable? = null
    private var rampStartedAtNanos: Long = 0L

    private var generation: Long = 0L

    var isSounding: Boolean = false
        private set

    var volume: Float = 0f
        private set

    fun start() {
        if (isSounding) return
        val armed = ++generation
        isSounding = true
        config = configSource()
        rampStartedAtNanos = timeSource.nowNanos()
        volume = config.volumeAt(0L)
        player.start(volume)
        if (config.isInstant) return
        rampTask = scheduler.schedulePeriodic(config.stepNanos, TAG_RAMP) {
            if (armed == generation) step()
        }
    }

    fun stop() {
        if (!isSounding) return
        generation++
        disarmRamp()
        isSounding = false
        volume = 0f
        player.stop()
    }

    private fun step() {
        val elapsed = timeSource.nowNanos() - rampStartedAtNanos
        volume = config.volumeAt(elapsed)
        player.setVolume(volume)
        if (elapsed >= config.rampNanos) disarmRamp()
    }

    private fun disarmRamp() {
        rampTask?.cancel()
        rampTask = null
    }

    private companion object {
        const val TAG_RAMP = "siren-ramp"
    }
}
