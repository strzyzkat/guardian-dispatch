package com.checkyoursenior.guardian.service

interface WatchdogPlatform {
    fun startMonitoringService(): IllegalStateException?

    fun enqueuePeriodicCheck()

    fun cancelPeriodicCheck()

    fun armHeartbeatAlarm()

    fun cancelHeartbeatAlarm()
}
