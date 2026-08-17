package com.checkyoursenior.guardian.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.AlarmManagerCompat
import com.checkyoursenior.guardian.common.DiagnosedComponent

class AndroidWindowAlarm(context: Context) : WindowAlarm, DiagnosedComponent {
    private val appContext = context.applicationContext

    @Volatile
    var lastExactAlarmRefusal: SecurityException? = null
        private set

    override val diagnosticName: String = "closing a false-alarm window on time"

    override val diagnosticFailure: String?
        get() = lastExactAlarmRefusal?.let {
            "exact alarms are not permitted, so a false-alarm window may close late ($it)"
        }

    override fun armWindowClose(inNanos: Long) {
        val alarms = appContext.getSystemService(AlarmManager::class.java) ?: return
        val atMillis = SystemClock.elapsedRealtime() + inNanos / NANOS_PER_MILLI
        try {
            AlarmManagerCompat.setExactAndAllowWhileIdle(
                alarms,
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                atMillis,
                closeIntent(),
            )
        } catch (e: SecurityException) {
            lastExactAlarmRefusal = e
            alarms.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, atMillis, closeIntent())
        }
    }

    override fun cancelWindowClose() {
        appContext.getSystemService(AlarmManager::class.java)?.cancel(closeIntent())
    }

    private fun closeIntent(): PendingIntent = PendingIntent.getBroadcast(
        appContext,
        WINDOW_CLOSE_REQUEST_CODE,
        Intent(appContext, WindowCloseReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val WINDOW_CLOSE_REQUEST_CODE = 1036

        const val NANOS_PER_MILLI = 1_000_000L
    }
}
