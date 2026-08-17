package com.checkyoursenior.guardian.sensing.injection

import android.os.Handler
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.TimeSource

object SensorInjection {
    @Volatile
    var enabled: Boolean = false

    @Volatile
    var profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT

    @Volatile
    var active: SensorInjectionSource? = null
        internal set

    fun reset() {
        enabled = false
        active = null
        profile = DeviceSensorProfile.CONSERVATIVE_DEFAULT
    }
}

class InjectionSensorSourceFactory(
    private val hardware: (Handler, TimeSource) -> SensorSource,
) {
    fun create(handler: Handler, timeSource: TimeSource): SensorSource =
        if (SensorInjection.enabled) {
            SensorInjectionSource(handler, SensorInjection.profile)
                .also { SensorInjection.active = it }
        } else {
            hardware(handler, timeSource)
        }
}
