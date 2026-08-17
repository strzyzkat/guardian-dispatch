package com.checkyoursenior.guardian.feature.countdown

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.emergency.countdown.CountdownPresentation

class CountdownNotifications(private val context: Context) :
    CountdownPresentation, DiagnosedComponent {
    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_COUNTDOWN,
                context.getString(R.string.countdown_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.countdown_channel_description)
                enableVibration(true)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    var lastRaiseFailure: SecurityException? = null
        private set

    override val diagnosticName: String = "the countdown screen"

    override val diagnosticFailure: String?
        get() = lastRaiseFailure?.toString()

    override fun raise(incidentId: String) {
        ensureChannel()
        val notification = build(incidentId)
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (denied: SecurityException) {
            lastRaiseFailure = denied
        }
    }

    override fun dismiss(incidentId: String) {
        manager.cancel(NOTIFICATION_ID)
    }

    private fun build(incidentId: String): Notification {
        val intent = Intent(context, CountdownActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_INCIDENT_ID, incidentId)
        }
        val pending = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_countdown_alert)
            .setContentTitle(context.getString(R.string.countdown_notification_title))
            .setContentText(context.getString(R.string.countdown_notification_body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .build()
    }

    companion object {
        const val CHANNEL_COUNTDOWN: String = "guardian.countdown"

        const val NOTIFICATION_ID: Int = 1003

        const val EXTRA_INCIDENT_ID: String = "com.checkyoursenior.guardian.INCIDENT_ID"

        private const val REQUEST_CODE = 1003
    }
}
