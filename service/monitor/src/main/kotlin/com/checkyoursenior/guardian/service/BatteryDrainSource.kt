package com.checkyoursenior.guardian.service

interface BatteryDrainSource {
    val batteryDrainPercentPerHour: Double

    companion object {
        val None: BatteryDrainSource = object : BatteryDrainSource {
            override val batteryDrainPercentPerHour: Double get() = Double.NaN
        }
    }
}
