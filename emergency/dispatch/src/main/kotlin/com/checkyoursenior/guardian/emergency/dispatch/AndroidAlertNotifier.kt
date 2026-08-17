package com.checkyoursenior.guardian.emergency.dispatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.emergency.R

class AndroidAlertNotifier(private val context: Context) : AlertNotifier {
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DISPATCH,
                context.getString(R.string.dispatch_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.dispatch_channel_description)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
    }

    override fun notifyToSend(target: DispatchTarget, message: String): AlertNotifyResult {
        ensureChannel()
        if (!manager.areNotificationsEnabled()) {
            return AlertNotifyResult.Failed("notifications for Guardian are switched off", retryable = false)
        }
        return try {
            manager.notify(target.id, NOTIFICATION_ID, build(target, message))
            AlertNotifyResult.Posted
        } catch (denied: SecurityException) {
            AlertNotifyResult.Failed("Guardian may not post notifications ($denied)", retryable = false)
        }
    }

    private fun build(target: DispatchTarget, message: String): Notification {
        val compose = Intent(Intent.ACTION_SENDTO, Uri.fromParts(SMS_SCHEME, target.address, null)).apply {
            putExtra(EXTRA_SMS_BODY, message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pending = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            compose,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, CHANNEL_DISPATCH)
            .setSmallIcon(R.drawable.ic_alert_send)
            .setContentTitle(context.getString(R.string.dispatch_notification_title, target.displayName))
            .setContentText(context.getString(R.string.dispatch_notification_body))
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
    }

    companion object {
        const val CHANNEL_DISPATCH: String = "guardian.dispatch"

        const val NOTIFICATION_ID: Int = 1004

        const val EXTRA_SMS_BODY: String = "sms_body"

        const val SMS_SCHEME: String = "smsto"

        private const val REQUEST_CODE = 1004
    }
}
