package com.checkyoursenior.guardian.sensing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec

data class SensorInventory(
    val profile: DeviceSensorProfile,
    val sensors: Map<SensorChannel, Sensor>,
)

object SensorInventoryReader {
    private const val MICROS_PER_SECOND = 1_000_000f

    private val WANTED = mapOf(
        SensorChannel.ACCELEROMETER to Sensor.TYPE_ACCELEROMETER,
        SensorChannel.GYROSCOPE to Sensor.TYPE_GYROSCOPE,
        SensorChannel.PRESSURE to Sensor.TYPE_PRESSURE,
        SensorChannel.STEP_DETECTOR to Sensor.TYPE_STEP_DETECTOR,
    )

    fun read(context: Context, sensorManager: SensorManager): SensorInventory {
        val stepsAllowed = hasActivityRecognitionPermission(context)
        val found = LinkedHashMap<SensorChannel, Sensor>(WANTED.size)
        for ((channel, type) in WANTED) {
            val permitted = channel != SensorChannel.STEP_DETECTOR || stepsAllowed
            if (permitted) {
                sensorManager.getDefaultSensor(type)?.let { found[channel] = it }
            }
        }
        val profile = DeviceSensorProfile(
            id = deviceId(),
            sensors = found.map { (channel, sensor) -> specOf(channel, sensor) },
        )
        return SensorInventory(profile, found)
    }

    private fun specOf(channel: SensorChannel, sensor: Sensor): SensorSpec = SensorSpec(
        channel = channel,
        maxRange = sensor.maximumRange,
        resolution = sensor.resolution,
        maxRateHz = if (sensor.minDelay > 0) MICROS_PER_SECOND / sensor.minDelay else 0f,
        fifoMaxEventCount = sensor.fifoMaxEventCount,
        isWakeUpSensor = sensor.isWakeUpSensor,
    )

    private fun hasActivityRecognitionPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            true
        } else {
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun deviceId(): String =
        "${Build.MANUFACTURER}-${Build.MODEL}".lowercase().replace(WHITESPACE, "-")

    private val WHITESPACE = Regex("\\s+")
}
