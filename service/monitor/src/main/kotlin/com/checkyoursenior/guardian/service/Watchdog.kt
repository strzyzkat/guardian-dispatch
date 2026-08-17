package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.TimeSource
import javax.inject.Inject
import javax.inject.Singleton

enum class WatchdogAction {
    NOTHING,

    STAND_DOWN,

    RESTART,
}

data class WatchdogVerdict(
    val action: WatchdogAction,
    val gap: ServiceGap? = null,
    val refusal: IllegalStateException? = null,
)

@Singleton
class Watchdog @Inject constructor(
    private val enabledStore: MonitorEnabledStore,
    private val health: MonitorHealthSource,
    private val timeSource: TimeSource,
    private val effects: IncidentEffects,
    private val platform: WatchdogPlatform,
    private val config: EngineConfig,
) {
    @Volatile
    var lastVerdict: WatchdogVerdict? = null
        private set

    fun assess(nowNanos: Long, trigger: WatchdogTrigger): WatchdogVerdict {
        if (!enabledStore.enabled) return WatchdogVerdict(WatchdogAction.STAND_DOWN)

        val runningSince = health.runningSinceNanos
        if (runningSince == MonitorHealthSource.NEVER) {
            val reason =
                if (trigger == WatchdogTrigger.BOOT) {
                    ServiceGapReason.DEVICE_REBOOTED
                } else {
                    ServiceGapReason.SERVICE_NOT_RUNNING
                }
            return restart(reason, trigger, nowNanos, ServiceGap.UNKNOWN_GAP)
        }

        if (health.dormant) return WatchdogVerdict(WatchdogAction.NOTHING)

        val lastSignOfLife = maxOf(health.lastHeartbeatNanos, runningSince)
        val age = nowNanos - lastSignOfLife
        if (age > staleAfterNanos) {
            return restart(ServiceGapReason.STREAM_STALE, trigger, nowNanos, age)
        }
        return WatchdogVerdict(WatchdogAction.NOTHING)
    }

    fun check(trigger: WatchdogTrigger): WatchdogVerdict {
        val decided = assess(timeSource.nowNanos(), trigger)
        val verdict = when (decided.action) {
            WatchdogAction.STAND_DOWN -> {
                platform.cancelPeriodicCheck()
                platform.cancelHeartbeatAlarm()
                decided
            }

            WatchdogAction.NOTHING -> {
                arm()
                decided
            }

            WatchdogAction.RESTART -> {
                decided.gap?.let(effects::onServiceGap)
                val refusal = platform.startMonitoringService()
                arm()
                decided.copy(refusal = refusal)
            }
        }
        lastVerdict = verdict
        return verdict
    }

    fun onMonitoringEnabled(enabled: Boolean): Boolean {
        val saved = enabledStore.setEnabled(enabled)
        if (enabled) {
            arm()
        } else {
            platform.cancelPeriodicCheck()
            platform.cancelHeartbeatAlarm()
        }
        return saved || !enabled
    }

    private fun arm() {
        platform.enqueuePeriodicCheck()
        platform.armHeartbeatAlarm()
    }

    private fun restart(
        reason: ServiceGapReason,
        trigger: WatchdogTrigger,
        nowNanos: Long,
        gapNanos: Long,
    ) = WatchdogVerdict(
        WatchdogAction.RESTART,
        ServiceGap(reason, trigger, nowNanos, gapNanos),
    )

    private val staleAfterNanos: Long get() = config.heartbeatPeriodNanos * MISSED_HEARTBEATS

    private companion object {
        const val MISSED_HEARTBEATS = 3
    }
}
