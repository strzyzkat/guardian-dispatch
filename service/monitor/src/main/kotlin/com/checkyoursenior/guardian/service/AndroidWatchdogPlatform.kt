package com.checkyoursenior.guardian.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.checkyoursenior.guardian.common.DiagnosedComponent
import java.util.concurrent.TimeUnit

class AndroidWatchdogPlatform(context: Context) : WatchdogPlatform, DiagnosedComponent {
    private val appContext = context.applicationContext

    override fun startMonitoringService(): IllegalStateException? = try {
        ContextCompat.startForegroundService(appContext, MonitoringService.watchdogRestartIntent(appContext))
        null
    } catch (e: IllegalStateException) {
        e
    }

    override fun enqueuePeriodicCheck() {
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(PERIOD_MINUTES, TimeUnit.MINUTES).build(),
        )
    }

    override fun cancelPeriodicCheck() {
        WorkManager.getInstance(appContext).cancelUniqueWork(WORK_NAME)
    }

    override fun armHeartbeatAlarm() {
        val alarms = appContext.getSystemService(AlarmManager::class.java) ?: return
        val atMillis = SystemClock.elapsedRealtime() + TimeUnit.MINUTES.toMillis(PERIOD_MINUTES)
        try {
            AlarmManagerCompat.setExactAndAllowWhileIdle(
                alarms,
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                atMillis,
                heartbeatIntent(),
            )
        } catch (e: SecurityException) {
            lastExactAlarmRefusal = e
            alarms.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, atMillis, heartbeatIntent())
        }
    }

    override fun cancelHeartbeatAlarm() {
        appContext.getSystemService(AlarmManager::class.java)?.cancel(heartbeatIntent())
    }

    @Volatile
    var lastExactAlarmRefusal: SecurityException? = null
        private set

    override val diagnosticName: String = "checking on the monitor punctually"

    override val diagnosticFailure: String?
        get() = lastExactAlarmRefusal?.let {
            "exact alarms are not permitted, so the watchdog's checks may run late ($it)"
        }

    private fun heartbeatIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        HEARTBEAT_REQUEST_CODE,
        Intent(appContext, HeartbeatReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val WORK_NAME = "guardian-watchdog"
        const val HEARTBEAT_REQUEST_CODE = 1022
        const val PERIOD_MINUTES = 15L
    }
}
