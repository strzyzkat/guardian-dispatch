package com.checkyoursenior.guardian.model.sensing

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SensitivityFloorTest {
    private val withGyroscope: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT

    private val withoutGyroscope: DeviceSensorProfile = withGyroscope.copy(
        sensors = withGyroscope.sensors.filterNot { it.channel == SensorChannel.GYROSCOPE },
    )

    @Test
    fun `a device with a gyroscope runs the profile it was given`() {
        SensitivityProfile.entries.forEach { chosen ->
            assertEquals(chosen, SensitivityFloor.forDevice(chosen, withGyroscope), "$chosen")
        }
    }

    @Test
    fun `no gyroscope forces the two loose profiles down to BALANCED`() {
        assertEquals(
            SensitivityProfile.BALANCED,
            SensitivityFloor.forDevice(SensitivityProfile.HIGH, withoutGyroscope),
        )
        assertEquals(
            SensitivityProfile.BALANCED,
            SensitivityFloor.forDevice(SensitivityProfile.FRAIL, withoutGyroscope),
        )
    }

    @Test
    fun `no gyroscope leaves a stricter profile alone`() {
        assertEquals(
            SensitivityProfile.LOW,
            SensitivityFloor.forDevice(SensitivityProfile.LOW, withoutGyroscope),
        )
        assertEquals(
            SensitivityProfile.BALANCED,
            SensitivityFloor.forDevice(SensitivityProfile.BALANCED, withoutGyroscope),
        )
    }

    @Test
    fun `the clamped config is BALANCED's thresholds and not FRAIL's under a new name`() {
        val frail = EngineConfig.forProfile(SensitivityProfile.FRAIL)

        val clamped = SensitivityFloor.applyTo(frail, withoutGyroscope)

        assertEquals(EngineConfig.forProfile(SensitivityProfile.BALANCED), clamped)
        assertEquals(SensitivityProfile.BALANCED, clamped.sensitivityProfile)
    }

    @Test
    fun `a config that needs no clamping is returned untouched`() {
        val frail = EngineConfig.forProfile(SensitivityProfile.FRAIL)
        assertSame(frail, SensitivityFloor.applyTo(frail, withGyroscope))

        val low = EngineConfig.forProfile(SensitivityProfile.LOW)
        assertSame(low, SensitivityFloor.applyTo(low, withoutGyroscope))
    }

    @Test
    fun `the ceiling is BALANCED`() {
        assertEquals(SensitivityProfile.BALANCED, SensitivityFloor.CEILING)
    }
}
