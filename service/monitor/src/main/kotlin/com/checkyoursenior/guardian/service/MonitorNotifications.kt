package com.checkyoursenior.guardian.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.checkyoursenior.guardian.common.DiagnosedComponent

class MonitorNotifications(private val context: Context) : DiagnosedComponent {
    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                context.getString(R.string.monitor_channel_status_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.monitor_channel_status_description)
                setShowBadge(false)
                enableVibration(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROBLEM,
                context.getString(R.string.monitor_channel_problem_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.monitor_channel_problem_description)
                enableVibration(true)
            },
        )
    }

    fun buildStatus(state: MonitorUiState): Notification =
        NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(iconFor(state.status))
            .setContentTitle(context.getString(headlineFor(state.status)))
            .setContentText(context.getString(subLineFor(state)))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

    fun buildProblem(state: MonitorUiState): Notification =
        NotificationCompat.Builder(context, CHANNEL_PROBLEM)
            .setSmallIcon(R.drawable.ic_monitor_alert)
            .setContentTitle(context.getString(R.string.monitor_status_problem))
            .setContentText(context.getString(subLineFor(state)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()

    @StringRes
    private fun headlineFor(status: MonitorStatus): Int = when (status) {
        MonitorStatus.MONITORING -> R.string.monitor_status_monitoring
        MonitorStatus.PAUSED -> R.string.monitor_status_paused
        MonitorStatus.DEGRADED -> R.string.monitor_status_degraded
        MonitorStatus.PROBLEM -> R.string.monitor_status_problem
    }

    @StringRes
    private fun subLineFor(state: MonitorUiState): Int = when (state.detail) {
        MonitorDetail.PAUSED_BY_USER -> R.string.monitor_detail_paused_by_user
        MonitorDetail.NO_BAROMETER -> R.string.monitor_detail_no_barometer
        MonitorDetail.COARSE_LOCATION_ONLY -> R.string.monitor_detail_coarse_location_only
        MonitorDetail.NO_VITALS_SOURCE -> R.string.monitor_detail_no_vitals_source
        MonitorDetail.NO_GYROSCOPE -> R.string.monitor_detail_no_gyroscope
        MonitorDetail.SENSOR_RATE_CAPPED -> R.string.monitor_detail_sensor_rate_capped
        MonitorDetail.SENSOR_LOST -> R.string.monitor_detail_sensor_lost
        MonitorDetail.ENABLED_FLAG_NOT_SAVED -> R.string.monitor_detail_enabled_flag_not_saved
        MonitorDetail.NO_ACCELEROMETER -> R.string.monitor_detail_no_accelerometer
        MonitorDetail.PERMISSION_REVOKED -> R.string.monitor_detail_permission_revoked
        MonitorDetail.STREAM_STALE -> R.string.monitor_detail_stream_stale
        MonitorDetail.SERVICE_RESTARTED -> R.string.monitor_detail_service_restarted
        MonitorDetail.START_NOT_ALLOWED -> R.string.monitor_detail_start_not_allowed
        MonitorDetail.MONITOR_FAILED -> R.string.monitor_detail_monitor_failed
        null -> if (state.status == MonitorStatus.MONITORING) {
            R.string.monitor_status_monitoring
        } else {
            R.string.monitor_detail_unknown
        }
    }

    @DrawableRes
    private fun iconFor(status: MonitorStatus): Int = when (status) {
        MonitorStatus.MONITORING -> R.drawable.ic_monitor_shield_check
        MonitorStatus.PAUSED -> R.drawable.ic_monitor_pause
        MonitorStatus.DEGRADED -> R.drawable.ic_monitor_shield_alert
        MonitorStatus.PROBLEM -> R.drawable.ic_monitor_alert
    }

    fun notifyStatus(notification: Notification) = post(STATUS_NOTIFICATION_ID, notification)

    fun notifyProblem(notification: Notification) = post(PROBLEM_NOTIFICATION_ID, notification)

    private fun post(id: Int, notification: Notification) {
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            lastPostFailure = e
        }
    }

    var lastPostFailure: SecurityException? = null
        private set

    override val diagnosticName: String = "the status notification"

    override val diagnosticFailure: String?
        get() = lastPostFailure?.toString()

    fun cancelProblem() = manager.cancel(PROBLEM_NOTIFICATION_ID)

    fun notificationsEnabled(): Boolean = manager.areNotificationsEnabled()

    companion object {
        const val CHANNEL_STATUS = "guardian.monitor.status"
        const val CHANNEL_PROBLEM = "guardian.monitor.problem"

        const val STATUS_NOTIFICATION_ID = 1001
        const val PROBLEM_NOTIFICATION_ID = 1002
    }
}
