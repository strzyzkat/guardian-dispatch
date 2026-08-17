package com.checkyoursenior.guardian.service

interface DormancyPlatform {
    val isScreenOn: Boolean

    val isCharging: Boolean

    fun armMotionWakeUp(onMotion: () -> Unit): Boolean

    fun cancelMotionWakeUp()

    fun armStationaryDetect(onStationary: () -> Unit): Boolean

    fun cancelStationaryDetect()
}
