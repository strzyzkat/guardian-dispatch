package com.checkyoursenior.guardian.sensing

import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSensorManager

@Implements(value = SensorManager::class, isInAndroidSdk = false)
class RecordingShadowSensorManager : ShadowSensorManager() {
    data class Registration(
        val sensorType: Int,
        val samplingPeriodUs: Int,
        val maxReportLatencyUs: Int,
        val onHandler: Boolean,
    )

    @Implementation
    override fun registerListener(
        listener: SensorEventListener?,
        sensor: Sensor?,
        samplingPeriodUs: Int,
        maxReportLatencyUs: Int,
        handler: Handler?,
    ): Boolean {
        registrations += Registration(
            sensorType = sensor?.type ?: -1,
            samplingPeriodUs = samplingPeriodUs,
            maxReportLatencyUs = maxReportLatencyUs,
            onHandler = handler != null,
        )
        registrationDenial?.let { throw it }
        return super.registerListener(listener, sensor, samplingPeriodUs, maxReportLatencyUs, handler)
    }

    @Implementation
    override fun unregisterListener(listener: SensorEventListener?, sensor: Sensor?) {
        unregistrations += sensor?.type ?: -1
        super.unregisterListener(listener, sensor)
    }

    @Implementation
    override fun unregisterListener(listener: SensorEventListener?) {
        unregisteredAll++
        super.unregisterListener(listener)
    }

    @Implementation
    override fun flush(listener: SensorEventListener?): Boolean {
        flushCount++
        return flushSupported
    }

    companion object {
        val registrations: MutableList<Registration> = mutableListOf()
        val unregistrations: MutableList<Int> = mutableListOf()
        var unregisteredAll: Int = 0
        var flushCount: Int = 0
        var flushSupported: Boolean = true

        var registrationDenial: SecurityException? = null

        fun reset() {
            registrations.clear()
            unregistrations.clear()
            unregisteredAll = 0
            flushCount = 0
            flushSupported = true
            registrationDenial = null
        }

        fun registrationsFor(sensorType: Int): List<Registration> =
            registrations.filter { it.sensorType == sensorType }

        fun lastRegistrationFor(sensorType: Int): Registration? =
            registrationsFor(sensorType).lastOrNull()
    }
}
