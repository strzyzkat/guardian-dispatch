package com.checkyoursenior.guardian.data.location

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.common.DiagnosedComponent

enum class LocationAvailability {
    AVAILABLE,

    PERMISSION_DENIED,

    LOCATION_DISABLED,

    NO_PROVIDER,
}

interface LocationProvider {
    fun availability(): LocationAvailability

    fun coarseOnly(): Boolean

    fun requestLastKnown(onResult: (GeoFix?) -> Unit)

    fun requestUpdates(onFix: (GeoFix) -> Unit): Cancellable
}

interface DiagnosedLocationProvider : LocationProvider, DiagnosedComponent
