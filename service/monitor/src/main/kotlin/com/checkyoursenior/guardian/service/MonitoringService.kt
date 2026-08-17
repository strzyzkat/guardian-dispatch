package com.checkyoursenior.guardian.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MonitoringService : Service() {
    private lateinit var notifications: MonitorNotifications
    private lateinit var diagnostics: ServiceDiagnostics
    private lateinit var controller: MonitorController
    private lateinit var watchdog: Watchdog
    private lateinit var unresolvedIncidents: IncidentResumption

    private var vitalsAvailability: VitalsAvailabilityCache? = null

    private var scope: CoroutineScope? = null

    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        controller = (application as? MonitorControllerOwner)?.monitorController
            ?: error(
                "The Application must implement MonitorControllerOwner. " +
                    "MonitoringService cannot monitor anything without a MonitorController, and " +
                    "failing loudly here is the only outcome that is not a service which looks " +
                    "alive and watches nothing.",
            )
        watchdog = requireWatchdog()
        vitalsAvailability = (application as? VitalsAvailabilityOwner)?.vitalsAvailability
        unresolvedIncidents = (application as? UnresolvedIncidentOwner)?.unresolvedIncidents
            ?: error(
                "The Application must implement UnresolvedIncidentOwner. Without it resumption is dead " +
                    "code, and the failure mode is a phone that reboots mid-countdown and comes " +
                    "back up watching for the *next* fall while the one that already happened is " +
                    "never mentioned again.",
            )

        val parts = (application as? ServiceDiagnosticsOwner)
            ?: error(
                "The Application must implement ServiceDiagnosticsOwner. Building a " +
                    "MonitorNotifications here instead would post through one instance while " +
                    "the diagnostics screen read another, so a refused notification would report " +
                    "\"nothing has failed\".",
            )
        notifications = parts.monitorNotifications
        diagnostics = parts.serviceDiagnostics
        notifications.ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            watchdog.onMonitoringEnabled(false)
            shutDown()
            return START_NOT_STICKY
        }
        val repair = intent?.action == ACTION_WATCHDOG_RESTART
        startMonitoring(restarted = repair || intent == null, repair = repair)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoring(restarted: Boolean, repair: Boolean) {
        val state = controller.state.value.let {
            if (restarted && it.status == MonitorStatus.MONITORING) {
                it.copy(detail = MonitorDetail.SERVICE_RESTARTED)
            } else {
                it
            }
        }
        unresolvedIncidents.resumeIfPending()

        if (!goForeground(state)) return
        enabledFlagUnsaved = !watchdog.onMonitoringEnabled(true)

        if (repair) controller.restart() else if (scope == null) controller.start()
        if (scope != null) return

        val running = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + publishFailed)
        scope = running
        running.launch {
            controller.state.collect { render(it) }
        }
        val vitals = vitalsAvailability
        if (vitals != null) {
            running.launch {
                vitals.refresh()
                (controller as? EngineHost)?.refreshCapabilities()
            }
        }
    }

    private val publishFailed = CoroutineExceptionHandler { _, throwable ->
        diagnostics.lastPublishFailure = throwable
        render(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.MONITOR_FAILED, throwable.toString()))
    }

    private fun goForeground(state: MonitorUiState): Boolean {
        try {
            ServiceCompat.startForeground(
                this,
                MonitorNotifications.STATUS_NOTIFICATION_ID,
                notifications.buildStatus(state),
                grantedForegroundServiceType(),
            )
            foregroundStarted = true
        } catch (e: SecurityException) {
            diagnostics.lastForegroundFailure = e
            render(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.START_NOT_ALLOWED, e.message))
            return false
        } catch (e: IllegalStateException) {
            diagnostics.lastForegroundFailure = e
            render(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.START_NOT_ALLOWED, e.message))
            return false
        }
        render(state)
        return true
    }

    private fun grantedForegroundServiceType(): Int =
        if (hasPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ||
            hasPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
        ) {
            FOREGROUND_SERVICE_TYPE
        } else {
            @Suppress("InlinedApi")
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        }

    private fun hasPermission(permission: String): Boolean =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private var enabledFlagUnsaved = false

    private fun render(state: MonitorUiState) = renderDecorated(decorate(state))

    private fun decorate(state: MonitorUiState): MonitorUiState =
        if (enabledFlagUnsaved && state.status == MonitorStatus.MONITORING) {
            state.copy(
                status = MonitorDetail.ENABLED_FLAG_NOT_SAVED.status,
                detail = MonitorDetail.ENABLED_FLAG_NOT_SAVED,
            )
        } else {
            state
        }

    private fun renderDecorated(state: MonitorUiState) {
        notifications.notifyStatus(notifications.buildStatus(state))
        if (state.status == MonitorStatus.PROBLEM) {
            notifications.notifyProblem(notifications.buildProblem(state))
        } else {
            notifications.cancelProblem()
        }
    }

    private fun shutDown() {
        scope?.cancel()
        scope = null
        controller.stop()
        notifications.cancelProblem()
        if (foregroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.checkyoursenior.guardian.service.action.STOP"

        const val ACTION_WATCHDOG_RESTART = "com.checkyoursenior.guardian.service.action.WATCHDOG_RESTART"

        @Suppress("InlinedApi")
        private const val FOREGROUND_SERVICE_TYPE =
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION

        fun startIntent(context: Context): Intent = Intent(context, MonitoringService::class.java)

        fun stopIntent(context: Context): Intent =
            Intent(context, MonitoringService::class.java).setAction(ACTION_STOP)

        fun watchdogRestartIntent(context: Context): Intent =
            Intent(context, MonitoringService::class.java).setAction(ACTION_WATCHDOG_RESTART)
    }
}
