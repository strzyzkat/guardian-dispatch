package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.data.location.LocationProvider

internal fun capabilitiesOf(
    location: LocationProvider,
    vitals: VitalsAvailability?,
): Set<MonitorDetail> = buildSet {
    if (location.coarseOnly()) add(MonitorDetail.COARSE_LOCATION_ONLY)
    if (vitals.isPhonesFault()) add(MonitorDetail.NO_VITALS_SOURCE)
}

private fun VitalsAvailability?.isPhonesFault(): Boolean = when (this) {
    VitalsAvailability.NOT_INSTALLED,
    VitalsAvailability.UPDATE_REQUIRED,
    VitalsAvailability.UNREACHABLE,
    -> true

    VitalsAvailability.AVAILABLE,
    VitalsAvailability.PERMISSION_DENIED,
    null,
    -> false
}
