package com.checkyoursenior.guardian.service

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.os.PowerManager
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowService

internal class FakeMonitorController(
    initial: MonitorUiState = MonitorUiState(MonitorStatus.MONITORING),
) : MonitorController {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<MonitorUiState> = mutable

    var starts: Int = 0
        private set
    var stops: Int = 0
        private set
    var restarts: Int = 0
        private set

    override fun start() {
        starts++
    }

    override fun stop() {
        stops++
    }

    override fun restart() {
        restarts++
    }

    fun push(state: MonitorUiState) {
        mutable.value = state
    }
}

internal class TestApp :
    Application(),
    MonitorControllerOwner,
    WatchdogOwner,
    UnresolvedIncidentOwner,
    ServiceDiagnosticsOwner,
    DataRetentionOwner {
    var installed: MonitorController = FakeMonitorController()

    override val serviceDiagnostics: ServiceDiagnostics = ServiceDiagnostics()

    private val notifications = lazy { MonitorNotifications(this) }

    override val monitorNotifications: MonitorNotifications get() = notifications.value

    val notificationsWereTaken: Boolean get() = notifications.isInitialized()

    val enabledStore = FakeEnabledStore(enabled = false)
    val health = FakeHealthSource()
    val clock = SettableClock()
    val effects = RecordingEffects()
    val watchdogPlatform = RecordingWatchdogPlatform()

    var installedWatchdog: Watchdog =
        watchdogOver(enabledStore, health, clock, effects, watchdogPlatform)

    val resumptions: MutableList<Unit> = mutableListOf()

    var installedResumption: IncidentResumption = IncidentResumption {
        resumptions += Unit
        false
    }

    val sweeps: MutableList<Unit> = mutableListOf()

    var installedRetention: DataRetention = object : DataRetention {
        override suspend fun sweep(): RetentionSweep {
            sweeps += Unit
            return RetentionSweep.NOTHING
        }
    }

    override val monitorController: MonitorController get() = installed
    override val watchdog: Watchdog get() = installedWatchdog
    override val unresolvedIncidents: IncidentResumption get() = installedResumption
    override val dataRetention: DataRetention get() = installedRetention
}

internal class UnwiredApp : Application()

internal class UndiagnosedApp :
    Application(),
    MonitorControllerOwner,
    WatchdogOwner,
    UnresolvedIncidentOwner {
    override val monitorController: MonitorController = FakeMonitorController()
    override val watchdog: Watchdog = watchdogOver(
        FakeEnabledStore(enabled = false),
        FakeHealthSource(),
        SettableClock(),
        RecordingEffects(),
        RecordingWatchdogPlatform(),
    )
    override val unresolvedIncidents: IncidentResumption = IncidentResumption { false }
}

internal class HalfWiredApp : Application(), MonitorControllerOwner, WatchdogOwner {
    override val monitorController: MonitorController = FakeMonitorController()
    override val watchdog: Watchdog = watchdogOver(
        FakeEnabledStore(enabled = false),
        FakeHealthSource(),
        SettableClock(),
        RecordingEffects(),
        RecordingWatchdogPlatform(),
    )
}

internal class ThrowingMonitorController(
    private val boom: Throwable = IllegalStateException("the host fell over"),
) : MonitorController {
    @OptIn(ExperimentalForInheritanceCoroutinesApi::class)
    override val state: StateFlow<MonitorUiState> = object : StateFlow<MonitorUiState> {
        override val value = MonitorUiState(MonitorStatus.MONITORING)
        override val replayCache: List<MonitorUiState> = listOf(value)

        override suspend fun collect(collector: FlowCollector<MonitorUiState>): Nothing = throw boom
    }

    override fun start() = Unit

    override fun stop() = Unit

    override fun restart() = Unit
}

@Implements(Service::class)
class RecordingShadowService : ShadowService() {
    @Implementation
    override fun startForeground(id: Int, notification: Notification, foregroundServiceType: Int) {
        lastTypePassed = foregroundServiceType
        throwOnStartForeground?.let { throw it }
        super.startForeground(id, notification, foregroundServiceType)
    }

    companion object {
        var lastTypePassed: Int = 0

        var throwOnStartForeground: RuntimeException? = null
    }
}

@Implements(PowerManager::class)
class RecordingShadowPowerManager : ShadowPowerManager() {
    @Implementation
    override fun newWakeLock(flags: Int, tag: String?): PowerManager.WakeLock {
        lastLevelRequested = flags and WAKE_LOCK_LEVEL_MASK
        return super.newWakeLock(flags, tag)
    }

    companion object {
        const val WAKE_LOCK_LEVEL_MASK = 0x0000ffff

        var lastLevelRequested: Int = 0
    }
}

@Implements(NotificationManager::class)
class RefusingShadowNotificationManager : ShadowNotificationManager() {
    @Implementation
    override fun notify(tag: String?, id: Int, notification: Notification) {
        throw SecurityException("POST_NOTIFICATIONS denied")
    }
}

@Implements(AlarmManager::class)
class RefusingShadowAlarmManager : ShadowAlarmManager() {
    @Implementation
    override fun setExactAndAllowWhileIdle(type: Int, triggerAtTime: Long, operation: PendingIntent?) {
        throw SecurityException("SCHEDULE_EXACT_ALARM not granted")
    }
}

@Implements(Service::class)
class RefusingShadowService : ShadowService() {
    @Implementation
    override fun startForeground(id: Int, notification: Notification, foregroundServiceType: Int) {
        error("startForeground() not allowed from background")
    }
}
