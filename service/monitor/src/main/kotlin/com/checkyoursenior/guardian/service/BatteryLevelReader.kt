package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.BatteryManager

interface BatteryLevelReader {
    val capacityPercent: Int

    val isCharging: Boolean

    companion object {
        const val UNKNOWN = -1
    }
}

class AndroidBatteryLevelReader(context: Context) : BatteryLevelReader {
    private val batteryManager =
        context.applicationContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    override val capacityPercent: Int
        get() {
            val raw = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?: return BatteryLevelReader.UNKNOWN
            return if (raw in 0..MAX_PERCENT) raw else BatteryLevelReader.UNKNOWN
        }

    override val isCharging: Boolean get() = batteryManager?.isCharging ?: false

    private companion object {
        const val MAX_PERCENT = 100
    }
}
