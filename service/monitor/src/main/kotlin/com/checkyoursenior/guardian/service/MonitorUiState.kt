package com.checkyoursenior.guardian.service

enum class MonitorStatus {
    MONITORING,

    PAUSED,

    DEGRADED,

    PROBLEM,
}

enum class MonitorDetail(val status: MonitorStatus) {
    PAUSED_BY_USER(MonitorStatus.PAUSED),

    NO_BAROMETER(MonitorStatus.DEGRADED),

    NO_GYROSCOPE(MonitorStatus.DEGRADED),

    SENSOR_RATE_CAPPED(MonitorStatus.DEGRADED),

    SENSOR_LOST(MonitorStatus.DEGRADED),

    ENABLED_FLAG_NOT_SAVED(MonitorStatus.DEGRADED),

    COARSE_LOCATION_ONLY(MonitorStatus.DEGRADED),

    NO_VITALS_SOURCE(MonitorStatus.DEGRADED),

    NO_ACCELEROMETER(MonitorStatus.PROBLEM),

    PERMISSION_REVOKED(MonitorStatus.PROBLEM),

    STREAM_STALE(MonitorStatus.PROBLEM),

    SERVICE_RESTARTED(MonitorStatus.MONITORING),

    START_NOT_ALLOWED(MonitorStatus.PROBLEM),

    MONITOR_FAILED(MonitorStatus.PROBLEM),
}

data class MonitorUiState(
    val status: MonitorStatus,
    val detail: MonitorDetail? = null,
    val diagnostic: String? = null,
)
