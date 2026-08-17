package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel

internal class FakeDormancySettings(
    override var dormantTierEnabled: Boolean = true,
    var writable: Boolean = true,
) : DormancySettings {
    override fun setDormantTierEnabled(value: Boolean): Boolean {
        dormantTierEnabled = value
        return writable
    }
}

internal class FakeDormancyPlatform(
    override var isScreenOn: Boolean = false,
    override var isCharging: Boolean = true,
    var hasMotionSensor: Boolean = true,
    var hasStationarySensor: Boolean = true,
) : DormancyPlatform {
    val calls = mutableListOf<String>()

    private var onMotion: (() -> Unit)? = null
    private var onStationary: (() -> Unit)? = null

    val motionArmed: Boolean get() = onMotion != null
    val stationaryArmed: Boolean get() = onStationary != null

    override fun armMotionWakeUp(onMotion: () -> Unit): Boolean {
        calls += "armMotion"
        if (!hasMotionSensor) return false
        this.onMotion = onMotion
        return true
    }

    override fun cancelMotionWakeUp() {
        calls += "cancelMotion"
        onMotion = null
    }

    override fun armStationaryDetect(onStationary: () -> Unit): Boolean {
        calls += "armStationary"
        if (!hasStationarySensor) return false
        this.onStationary = onStationary
        return true
    }

    override fun cancelStationaryDetect() {
        calls += "cancelStationary"
        onStationary = null
    }

    fun fireMotion() {
        val callback = onMotion ?: error("no motion trigger is armed")
        onMotion = null
        callback()
    }

    fun fireStationary() {
        val callback = onStationary ?: error("no stationary trigger is armed")
        onStationary = null
        callback()
    }
}

internal fun accelSample(timestampNanos: Long, svmG: Float): ImuSample = ImuSample(
    timestampNanos = timestampNanos,
    channel = SensorChannel.ACCELEROMETER,
    v0 = 0f,
    v1 = 0f,
    v2 = svmG * STANDARD_GRAVITY,
)

private const val STANDARD_GRAVITY = 9.80665f
