package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec

internal object TestProfiles {
    val FULL: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT

    val WITH_STEP_DETECTOR: DeviceSensorProfile = FULL.copy(
        sensors = FULL.sensors + SensorSpec(SensorChannel.STEP_DETECTOR, 1f, 1f, maxRateHz = 0f),
    )

    val NO_FIFO: DeviceSensorProfile = withAccelerometer { it.copy(fifoMaxEventCount = 0) }

    val NO_BAROMETER: DeviceSensorProfile = FULL.copy(
        sensors = FULL.sensors.filterNot { it.channel == SensorChannel.PRESSURE },
    )

    val NO_GYROSCOPE: DeviceSensorProfile = FULL.copy(
        sensors = FULL.sensors.filterNot { it.channel == SensorChannel.GYROSCOPE },
    )

    val NO_ACCELEROMETER: DeviceSensorProfile = FULL.copy(
        sensors = FULL.sensors.filterNot { it.channel == SensorChannel.ACCELEROMETER },
    )

    private fun withAccelerometer(edit: (SensorSpec) -> SensorSpec): DeviceSensorProfile =
        FULL.copy(
            sensors = FULL.sensors.map {
                if (it.channel == SensorChannel.ACCELEROMETER) edit(it) else it
            },
        )
}
