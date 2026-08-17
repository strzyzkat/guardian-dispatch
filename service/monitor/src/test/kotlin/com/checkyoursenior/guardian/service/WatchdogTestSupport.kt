package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.TimeSource

internal class FakeEnabledStore(enabled: Boolean = true) : MonitorEnabledStore {
    override var enabled: Boolean = enabled
        private set

    var persists: Boolean = true

    val writes: MutableList<Boolean> = mutableListOf()

    override fun setEnabled(value: Boolean): Boolean {
        writes += value
        enabled = value
        return persists
    }
}

internal class FakeHealthSource(
    override var runningSinceNanos: Long = MonitorHealthSource.NEVER,
    override var lastHeartbeatNanos: Long = MonitorHealthSource.NEVER,
    override var dormant: Boolean = false,
) : MonitorHealthSource

internal class SettableClock(var nanos: Long = 0L) : TimeSource {
    override fun nowNanos(): Long = nanos
}

internal class RecordingWatchdogPlatform(
    var refusal: IllegalStateException? = null,
    val calls: MutableList<String> = mutableListOf(),
) : WatchdogPlatform {
    var starts = 0
        private set

    override fun startMonitoringService(): IllegalStateException? {
        starts++
        calls += "start"
        return refusal
    }

    override fun enqueuePeriodicCheck() {
        calls += "enqueue"
    }

    override fun cancelPeriodicCheck() {
        calls += "cancelWork"
    }

    override fun armHeartbeatAlarm() {
        calls += "armAlarm"
    }

    override fun cancelHeartbeatAlarm() {
        calls += "cancelAlarm"
    }
}

internal class LoggingEffects(private val calls: MutableList<String>) : IncidentEffects {
    val gaps = mutableListOf<ServiceGap>()

    override fun onFallConfirmed(verdict: FallVerdict) = Unit

    override fun onCandidateRejected(verdict: FallVerdict) = Unit

    override fun onServiceGap(gap: ServiceGap) {
        gaps += gap
        calls += "gap"
    }
}

internal fun watchdogOver(
    enabled: FakeEnabledStore = FakeEnabledStore(),
    health: FakeHealthSource = FakeHealthSource(),
    clock: SettableClock = SettableClock(),
    effects: RecordingEffects = RecordingEffects(),
    platform: RecordingWatchdogPlatform = RecordingWatchdogPlatform(),
    config: EngineConfig = EngineConfig(),
): Watchdog = Watchdog(enabled, health, clock, effects, platform, config)
