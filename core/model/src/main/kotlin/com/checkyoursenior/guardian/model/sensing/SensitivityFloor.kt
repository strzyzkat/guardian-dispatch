package com.checkyoursenior.guardian.model.sensing

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel

object SensitivityFloor {
    val CEILING: SensitivityProfile = SensitivityProfile.BALANCED

    fun forDevice(chosen: SensitivityProfile, sensors: DeviceSensorProfile): SensitivityProfile =
        if (sensors.has(SensorChannel.GYROSCOPE) || strictness(chosen) <= strictness(CEILING)) {
            chosen
        } else {
            CEILING
        }

    fun applyTo(config: EngineConfig, sensors: DeviceSensorProfile): EngineConfig {
        val effective = forDevice(config.sensitivityProfile, sensors)
        return if (effective == config.sensitivityProfile) config else EngineConfig.forProfile(effective)
    }

    private enum class Strictness { STRICTEST, STRICT, LOOSE, LOOSEST }

    private fun strictness(profile: SensitivityProfile): Strictness = when (profile) {
        SensitivityProfile.LOW -> Strictness.STRICTEST
        SensitivityProfile.BALANCED -> Strictness.STRICT
        SensitivityProfile.HIGH -> Strictness.LOOSE
        SensitivityProfile.FRAIL -> Strictness.LOOSEST
    }
}
