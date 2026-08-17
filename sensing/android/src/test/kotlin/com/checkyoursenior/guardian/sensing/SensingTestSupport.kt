package com.checkyoursenior.guardian.sensing

import android.hardware.Sensor
import android.hardware.SensorManager
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SensorSourceListener
import com.checkyoursenior.contract.TimeSource
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSensor
import org.robolectric.util.ReflectionHelpers

internal fun androidTypeOf(channel: SensorChannel): Int = when (channel) {
    SensorChannel.ACCELEROMETER -> Sensor.TYPE_ACCELEROMETER
    SensorChannel.GYROSCOPE -> Sensor.TYPE_GYROSCOPE
    SensorChannel.PRESSURE -> Sensor.TYPE_PRESSURE
    SensorChannel.STEP_DETECTOR -> Sensor.TYPE_STEP_DETECTOR
    else -> error("$channel has no registration in this app")
}

internal fun testSensor(
    type: Int,
    maxRange: Float,
    resolution: Float,
    minDelayUs: Int,
    fifoMaxEventCount: Int,
): Sensor {
    val sensor = ShadowSensor.newInstance(type)
    val shadow = Shadow.extract<ShadowSensor>(sensor)
    shadow.setMaximumRange(maxRange)
    shadow.setMinDelay(minDelayUs)
    ReflectionHelpers.setField(sensor, "mResolution", resolution)
    ReflectionHelpers.setField(sensor, "mFifoMaxEventCount", fifoMaxEventCount)
    return sensor
}

internal fun accelerometer(fifoMaxEventCount: Int = 300, minDelayUs: Int = 5_000): Sensor =
    testSensor(Sensor.TYPE_ACCELEROMETER, 156.9f, 0.0048f, minDelayUs, fifoMaxEventCount)

internal fun gyroscope(): Sensor =
    testSensor(Sensor.TYPE_GYROSCOPE, 34.9f, 0.001f, 5_000, 300)

internal fun barometer(): Sensor =
    testSensor(Sensor.TYPE_PRESSURE, 1100f, 0.01f, 100_000, 0)

internal fun stepDetector(): Sensor =
    testSensor(Sensor.TYPE_STEP_DETECTOR, 1f, 1f, 0, 0)

internal class TestClock(private var nowNanos: Long = 0L) : TimeSource {
    override fun nowNanos(): Long = nowNanos

    fun advanceNanos(delta: Long) {
        nowNanos += delta
    }

    fun setNanos(value: Long) {
        nowNanos = value
    }
}

internal class RecordingListener : SensorSourceListener {
    val samples: MutableList<ImuSample> = mutableListOf()
    val accuracies: MutableList<Pair<SensorChannel, SensorAccuracy>> = mutableListOf()
    val errors: MutableList<SensorSourceError> = mutableListOf()

    override fun onSample(sample: ImuSample) {
        samples += sample
    }

    override fun onAccuracyChanged(channel: SensorChannel, accuracy: SensorAccuracy) {
        accuracies += channel to accuracy
    }

    override fun onSourceError(error: SensorSourceError) {
        errors += error
    }

    fun samplesOn(channel: SensorChannel): List<ImuSample> = samples.filter { it.channel == channel }
}

internal fun SensorManager.shadow(): RecordingShadowSensorManager = Shadow.extract(this)
