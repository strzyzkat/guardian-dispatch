package com.checkyoursenior.guardian.feature.onboarding

import android.os.Build
import androidx.annotation.StringRes
import com.checkyoursenior.guardian.model.power.OemBatteryKiller

@StringRes
internal fun oemGuidanceFor(killer: OemBatteryKiller): Int? = when (killer) {
    OemBatteryKiller.XIAOMI -> R.string.onboarding_battery_oem_xiaomi
    OemBatteryKiller.HUAWEI -> R.string.onboarding_battery_oem_huawei
    OemBatteryKiller.SAMSUNG -> R.string.onboarding_battery_oem_samsung
    OemBatteryKiller.OPPO -> R.string.onboarding_battery_oem_oppo
    OemBatteryKiller.VIVO -> R.string.onboarding_battery_oem_vivo
    OemBatteryKiller.NONE -> null
}

internal fun thisPhonesKiller(): OemBatteryKiller =
    OemBatteryKiller.forManufacturer(Build.MANUFACTURER.orEmpty())
