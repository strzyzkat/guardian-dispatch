package com.checkyoursenior.guardian.service

import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEventListener
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSensorManager

@Implements(value = SensorManager::class, isInAndroidSdk = false)
class TriggeringShadowSensorManager : ShadowSensorManager() {
    @Implementation
    fun requestTriggerSensor(listener: TriggerEventListener?, sensor: Sensor?): Boolean {
        if (listener == null || sensor == null) return false
        if (!supported) return false
        armed[sensor.type] = listener
        requests += sensor.type
        return true
    }

    @Implementation
    fun cancelTriggerSensor(listener: TriggerEventListener?, sensor: Sensor?): Boolean {
        if (listener == null || sensor == null) return false
        cancellations += sensor.type
        if (armed[sensor.type] !== listener) return false
        armed.remove(sensor.type)
        return true
    }

    companion object {
        private val armed = mutableMapOf<Int, TriggerEventListener>()

        val requests: MutableList<Int> = mutableListOf()
        val cancellations: MutableList<Int> = mutableListOf()

        var supported: Boolean = true

        fun isArmed(sensorType: Int): Boolean = armed.containsKey(sensorType)

        fun fire(sensorType: Int) {
            val listener = armed.remove(sensorType) ?: error("no trigger armed for sensor type $sensorType")
            listener.onTrigger(null)
        }

        fun reset() {
            armed.clear()
            requests.clear()
            cancellations.clear()
            supported = true
        }
    }
}
