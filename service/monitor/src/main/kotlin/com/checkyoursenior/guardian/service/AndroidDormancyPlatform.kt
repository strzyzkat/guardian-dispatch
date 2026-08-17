package com.checkyoursenior.guardian.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.BatteryManager
import android.os.PowerManager

class AndroidDormancyPlatform(context: Context) : DormancyPlatform {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private val batteryManager = appContext.getSystemService(BatteryManager::class.java)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)

    override val isScreenOn: Boolean get() = powerManager?.isInteractive != false

    override val isCharging: Boolean get() = batteryManager?.isCharging == true

    private var motionListener: TriggerEventListener? = null
    private var stationaryListener: TriggerEventListener? = null

    override fun armMotionWakeUp(onMotion: () -> Unit): Boolean {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION) ?: return false
        cancelMotionWakeUp()
        val listener = oneShot {
            motionListener = null
            onMotion()
        }
        val armed = sensorManager.requestTriggerSensor(listener, sensor)
        motionListener = if (armed) listener else null
        return armed
    }

    override fun cancelMotionWakeUp() {
        val listener = motionListener ?: return
        motionListener = null
        sensorManager?.cancelTriggerSensor(listener, sensorManager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    override fun armStationaryDetect(onStationary: () -> Unit): Boolean {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STATIONARY_DETECT) ?: return false
        cancelStationaryDetect()
        val listener = oneShot {
            stationaryListener = null
            onStationary()
        }
        val armed = sensorManager.requestTriggerSensor(listener, sensor)
        stationaryListener = if (armed) listener else null
        return armed
    }

    override fun cancelStationaryDetect() {
        val listener = stationaryListener ?: return
        stationaryListener = null
        sensorManager?.cancelTriggerSensor(listener, sensorManager.getDefaultSensor(Sensor.TYPE_STATIONARY_DETECT))
    }

    private fun oneShot(body: () -> Unit): TriggerEventListener = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) = body()
    }
}
