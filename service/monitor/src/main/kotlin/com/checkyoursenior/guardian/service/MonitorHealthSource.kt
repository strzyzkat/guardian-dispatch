package com.checkyoursenior.guardian.service

interface MonitorHealthSource {
    val runningSinceNanos: Long

    val lastHeartbeatNanos: Long

    val dormant: Boolean

    companion object {
        const val NEVER = -1L
    }
}
