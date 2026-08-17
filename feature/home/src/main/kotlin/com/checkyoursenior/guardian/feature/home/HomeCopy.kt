package com.checkyoursenior.guardian.feature.home

import androidx.annotation.StringRes
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.service.MonitorDetail

@StringRes
internal fun headlineFor(status: HomeStatus): Int = when (status) {
    HomeStatus.MONITORING -> R.string.home_status_monitoring
    HomeStatus.PAUSED -> R.string.home_status_paused
    HomeStatus.DEGRADED -> R.string.home_status_degraded
    HomeStatus.PROBLEM -> R.string.home_status_problem
}

@StringRes
internal fun iconLabelFor(status: HomeStatus): Int = when (status) {
    HomeStatus.MONITORING -> R.string.home_status_icon_monitoring
    HomeStatus.PAUSED -> R.string.home_status_icon_paused
    HomeStatus.DEGRADED -> R.string.home_status_icon_degraded
    HomeStatus.PROBLEM -> R.string.home_status_icon_problem
}

@StringRes
internal fun sentenceFor(blocker: SelfTestBlocker): Int = when (blocker) {
    SelfTestBlocker.NO_SENSORS -> R.string.home_selftest_no_sensors
    SelfTestBlocker.NOT_MONITORING -> R.string.home_selftest_not_monitoring
    SelfTestBlocker.NO_CONTACTS -> R.string.home_selftest_no_contacts
    SelfTestBlocker.CONTACTS_UNREADABLE -> R.string.home_selftest_contacts_unreadable
    SelfTestBlocker.INCIDENT_IN_PROGRESS -> R.string.home_selftest_busy
}

@StringRes
internal fun sentenceFor(reason: HomeReason): Int = when (reason) {
    is HomeReason.Platform -> sentenceFor(reason.detail)
    is HomeReason.Setup -> sentenceFor(reason.gap)
    HomeReason.ContactsUnreadable -> R.string.home_reason_contacts_unreadable
}

@StringRes
internal fun sentenceFor(detail: MonitorDetail): Int = when (detail) {
    MonitorDetail.PAUSED_BY_USER -> R.string.home_reason_paused_by_user
    MonitorDetail.NO_BAROMETER -> R.string.home_reason_no_barometer
    MonitorDetail.COARSE_LOCATION_ONLY -> R.string.home_reason_coarse_location_only
    MonitorDetail.NO_VITALS_SOURCE -> R.string.home_reason_no_vitals_source
    MonitorDetail.NO_GYROSCOPE -> R.string.home_reason_no_gyroscope
    MonitorDetail.SENSOR_RATE_CAPPED -> R.string.home_reason_sensor_rate_capped
    MonitorDetail.SENSOR_LOST -> R.string.home_reason_sensor_lost
    MonitorDetail.ENABLED_FLAG_NOT_SAVED -> R.string.home_reason_enabled_flag_not_saved
    MonitorDetail.NO_ACCELEROMETER -> R.string.home_reason_no_accelerometer
    MonitorDetail.PERMISSION_REVOKED -> R.string.home_reason_permission_revoked
    MonitorDetail.STREAM_STALE -> R.string.home_reason_stream_stale
    MonitorDetail.SERVICE_RESTARTED -> R.string.home_reason_service_restarted
    MonitorDetail.START_NOT_ALLOWED -> R.string.home_reason_start_not_allowed
    MonitorDetail.MONITOR_FAILED -> R.string.home_reason_monitor_failed
}

@StringRes
internal fun sentenceFor(gap: SetupGap): Int = when (gap) {
    SetupGap.NO_GAIT_CONTEXT -> R.string.home_gap_no_gait_context
    SetupGap.NO_LOCATION_IN_ALERT -> R.string.home_gap_no_location_in_alert
    SetupGap.NO_LOCATION_WHEN_CLOSED -> R.string.home_gap_no_location_when_closed
    SetupGap.NO_VITALS_IN_ALERT -> R.string.home_gap_no_vitals_in_alert
    SetupGap.NO_CONTACTS -> R.string.home_gap_no_contacts
    SetupGap.MAY_BE_KILLED -> R.string.home_gap_may_be_killed
    SetupGap.SMS_NEEDS_A_TAP -> R.string.home_gap_sms_needs_a_tap
}
