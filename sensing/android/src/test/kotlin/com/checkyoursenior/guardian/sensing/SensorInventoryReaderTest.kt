package com.checkyoursenior.guardian.sensing

import android.Manifest
import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import com.checkyoursenior.contract.SensorChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RecordingShadowSensorManager::class])
class SensorInventoryReaderTest {
    private lateinit var application: Application
    private lateinit var sensorManager: SensorManager

    @Before
    fun setUp() {
        RecordingShadowSensorManager.reset()
        application = RuntimeEnvironment.getApplication()
        sensorManager = application.getSystemService(SensorManager::class.java)
    }

    private fun install(vararg sensors: Sensor) {
        sensors.forEach(sensorManager.shadow()::addSensor)
    }

    private fun read() = SensorInventoryReader.read(application, sensorManager)

    @Test
    fun the_profile_carries_the_range_and_resolution_saturation_is_measured_against() {
        install(accelerometer())

        val spec = read().profile.spec(SensorChannel.ACCELEROMETER)!!

        assertEquals(156.9f, spec.maxRange, 0.001f)
        assertEquals(0.0048f, spec.resolution, 0.00001f)
        assertEquals(300, spec.fifoMaxEventCount)
    }

    @Test
    fun the_maximum_rate_comes_from_the_platforms_own_min_delay() {
        install(accelerometer(minDelayUs = 5_000))

        assertEquals(200f, read().profile.spec(SensorChannel.ACCELEROMETER)!!.maxRateHz, 0.01f)
    }

    @Test
    fun an_on_change_sensor_reports_no_rate_rather_than_an_infinite_one() {
        install(accelerometer(), stepDetector())
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        assertEquals(0f, read().profile.spec(SensorChannel.STEP_DETECTOR)!!.maxRateHz, 0f)
    }

    @Test
    fun the_step_detector_is_dropped_when_activity_recognition_is_not_granted() {
        install(accelerometer(), stepDetector())

        val inventory = read()

        assertFalse(inventory.profile.has(SensorChannel.STEP_DETECTOR))
        assertNull(inventory.sensors[SensorChannel.STEP_DETECTOR])
    }

    @Test
    fun the_step_detector_is_used_once_activity_recognition_is_granted() {
        install(accelerometer(), stepDetector())
        shadowOf(application).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        val inventory = read()

        assertTrue(inventory.profile.has(SensorChannel.STEP_DETECTOR))
        assertEquals(Sensor.TYPE_STEP_DETECTOR, inventory.sensors[SensorChannel.STEP_DETECTOR]?.type)
    }

    @Test
    fun the_profile_and_the_registration_map_never_disagree_about_a_channel() {
        install(accelerometer(), gyroscope(), barometer(), stepDetector())

        val inventory = read()

        assertEquals(
            inventory.sensors.keys,
            inventory.profile.sensors.map { it.channel }.toSet(),
        )
    }

    @Test
    fun a_device_without_a_barometer_simply_has_no_pressure_channel() {
        install(accelerometer(), gyroscope())

        val inventory = read()

        assertFalse(inventory.profile.has(SensorChannel.PRESSURE))
        assertTrue(inventory.profile.has(SensorChannel.ACCELEROMETER))
        assertTrue(inventory.profile.has(SensorChannel.GYROSCOPE))
    }

    @Test
    fun the_device_id_is_a_model_not_a_serial() {
        install(accelerometer())

        val id = read().profile.id

        assertTrue(id.isNotBlank())
        assertEquals(id.lowercase(), id)
        assertFalse(id.contains(' '))
    }
}
