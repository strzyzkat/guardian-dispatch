package com.checkyoursenior.guardian.emergency.dispatch

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.emergency.R

class AndroidAlertOutcomeReporter(private val context: Context) :
    AlertOutcomeReporter, DiagnosedComponent {
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    @Volatile
    var lastFailure: String? = null
        private set

    override val diagnosticName: String = "telling you whether the alert was sent"

    override val diagnosticFailure: String?
        get() = lastFailure

    override fun onContactsNotReached(alert: UndeliveredAlert) {
        if (!manager.areNotificationsEnabled()) {
            lastFailure = "notifications for Guardian are switched off"
            return
        }
        try {
            manager.notify(NOTIFICATION_ID, build(alert))
            lastFailure = null
        } catch (denied: SecurityException) {
            lastFailure = "Guardian may not post notifications ($denied)"
        }
    }

    override fun onRetractionNotReached(retraction: UndeliveredRetraction) {
        if (!manager.areNotificationsEnabled()) {
            lastFailure = "notifications for Guardian are switched off"
            return
        }
        try {
            manager.notify(RETRACTION_NOTIFICATION_ID, buildRetraction(retraction))
            lastFailure = null
        } catch (denied: SecurityException) {
            lastFailure = "Guardian may not post notifications ($denied)"
        }
    }

    private fun buildRetraction(retraction: UndeliveredRetraction): Notification {
        val body = context.getString(R.string.dispatch_retraction_undelivered_body)
        return Notification.Builder(context, AndroidAlertNotifier.CHANNEL_DISPATCH)
            .setSmallIcon(R.drawable.ic_alert_send)
            .setContentTitle(
                context.resources.getQuantityString(
                    R.plurals.dispatch_retraction_undelivered_title,
                    retraction.contactsStillBelieving,
                    retraction.contactsStillBelieving,
                ),
            )
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_ERROR)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
    }

    private fun build(alert: UndeliveredAlert): Notification {
        val body = if (alert.localAlarmSounded) {
            context.getString(R.string.dispatch_undelivered_body_alarm_sounding)
        } else {
            context.getString(R.string.dispatch_undelivered_body_silent)
        }
        return Notification.Builder(context, AndroidAlertNotifier.CHANNEL_DISPATCH)
            .setSmallIcon(R.drawable.ic_alert_send)
            .setContentTitle(
                context.resources.getQuantityString(
                    R.plurals.dispatch_undelivered_title,
                    alert.contactsTried,
                    alert.contactsTried,
                ),
            )
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_ERROR)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID: Int = 1005

        const val RETRACTION_NOTIFICATION_ID: Int = 1006
    }
}
