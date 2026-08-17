package com.checkyoursenior.guardian.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.PowerManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBatteryManager
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [TriggeringShadowSensorManager::class])
class AndroidDormancyPlatformTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val batteryManager = context.getSystemService(BatteryManager::class.java)

    private lateinit var platform: AndroidDormancyPlatform

    @Before
    fun setUp() {
        TriggeringShadowSensorManager.reset()
        val shadow = Shadow.extract<ShadowSensorManager>(sensorManager)
        shadow.addSensor(ShadowSensor.newInstance(Sensor.TYPE_SIGNIFICANT_MOTION))
        shadow.addSensor(ShadowSensor.newInstance(Sensor.TYPE_STATIONARY_DETECT))
        platform = AndroidDormancyPlatform(context)
    }

    @After
    fun tearDown() = TriggeringShadowSensorManager.reset()

    private fun setScreenOn(on: Boolean) =
        Shadow.extract<ShadowPowerManager>(powerManager).turnScreenOn(on)

    private fun setCharging(charging: Boolean) =
        Shadow.extract<ShadowBatteryManager>(batteryManager).setIsCharging(charging)

    @Test
    fun `the screen check reads isInteractive`() {
        setScreenOn(true)
        assertTrue(platform.isScreenOn)

        setScreenOn(false)
        assertFalse(platform.isScreenOn)
    }

    @Test
    fun `charging is read from BatteryManager`() {
        setCharging(true)
        assertTrue(platform.isCharging)

        setCharging(false)
        assertFalse(platform.isCharging)
    }

    @Test
    fun `arming the wake-up registers TYPE_SIGNIFICANT_MOTION`() {
        assertTrue(platform.armMotionWakeUp {})

        assertEquals(listOf(Sensor.TYPE_SIGNIFICANT_MOTION), TriggeringShadowSensorManager.requests)
        assertTrue(TriggeringShadowSensorManager.isArmed(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    @Test
    fun `the wake-up callback runs when the hardware fires`() {
        var woken = 0
        platform.armMotionWakeUp { woken++ }

        TriggeringShadowSensorManager.fire(Sensor.TYPE_SIGNIFICANT_MOTION)

        assertEquals(1, woken)
    }

    @Test
    fun `a spent trigger is not cancelled again`() {
        platform.armMotionWakeUp {}
        TriggeringShadowSensorManager.fire(Sensor.TYPE_SIGNIFICANT_MOTION)

        platform.cancelMotionWakeUp()

        assertEquals(emptyList<Int>(), TriggeringShadowSensorManager.cancellations)
    }

    @Test
    fun `cancelling an armed wake-up disarms it`() {
        platform.armMotionWakeUp {}

        platform.cancelMotionWakeUp()

        assertEquals(listOf(Sensor.TYPE_SIGNIFICANT_MOTION), TriggeringShadowSensorManager.cancellations)
        assertFalse(TriggeringShadowSensorManager.isArmed(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    @Test
    fun `arming twice leaves one registration, not two`() {
        platform.armMotionWakeUp {}
        platform.armMotionWakeUp {}

        assertEquals(listOf(Sensor.TYPE_SIGNIFICANT_MOTION), TriggeringShadowSensorManager.cancellations)
        assertEquals(2, TriggeringShadowSensorManager.requests.size)
    }

    @Test
    fun `the stationary detector is the other trigger and is independent of the first`() {
        var stationary = 0
        assertTrue(platform.armStationaryDetect { stationary++ })
        platform.armMotionWakeUp {}

        TriggeringShadowSensorManager.fire(Sensor.TYPE_STATIONARY_DETECT)

        assertEquals(1, stationary)
        assertTrue(
            "waking must still be possible after a stationary detection",
            TriggeringShadowSensorManager.isArmed(Sensor.TYPE_SIGNIFICANT_MOTION),
        )
    }

    @Test
    fun `cancelling the stationary detector leaves the wake-up armed`() {
        platform.armMotionWakeUp {}
        platform.armStationaryDetect {}

        platform.cancelStationaryDetect()

        assertEquals(listOf(Sensor.TYPE_STATIONARY_DETECT), TriggeringShadowSensorManager.cancellations)
        assertTrue(TriggeringShadowSensorManager.isArmed(Sensor.TYPE_SIGNIFICANT_MOTION))
    }

    @Test
    fun `a platform that refuses the request reports it rather than pretending`() {
        TriggeringShadowSensorManager.supported = false

        assertFalse(platform.armMotionWakeUp {})
        assertFalse(platform.armStationaryDetect {})

        platform.cancelMotionWakeUp()
        platform.cancelStationaryDetect()
        assertEquals(emptyList<Int>(), TriggeringShadowSensorManager.cancellations)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [TriggeringShadowSensorManager::class])
class DormancyPlatformWithoutSensorsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() = TriggeringShadowSensorManager.reset()

    @Test
    fun `a device with no trigger sensors arms nothing and says so`() {
        val platform = AndroidDormancyPlatform(context)

        assertFalse(platform.armMotionWakeUp {})
        assertFalse(platform.armStationaryDetect {})
        assertEquals(emptyList<Int>(), TriggeringShadowSensorManager.requests)
    }

    @Test
    fun `cancelling on a device with no trigger sensors is harmless`() {
        val platform = AndroidDormancyPlatform(context)

        platform.cancelMotionWakeUp()
        platform.cancelStationaryDetect()

        assertEquals(emptyList<Int>(), TriggeringShadowSensorManager.cancellations)
    }
}
