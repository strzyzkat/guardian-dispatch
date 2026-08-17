package com.checkyoursenior.guardian.service

data class ServiceGap(
    val reason: ServiceGapReason,
    val trigger: WatchdogTrigger,
    val detectedAtNanos: Long,
    val gapNanos: Long,
) {
    companion object {
        const val UNKNOWN_GAP = -1L
    }
}

enum class ServiceGapReason {
    DEVICE_REBOOTED,

    SERVICE_NOT_RUNNING,

    STREAM_STALE,
}

enum class WatchdogTrigger {
    BOOT,

    PERIODIC_WORK,

    HEARTBEAT_ALARM,
}
