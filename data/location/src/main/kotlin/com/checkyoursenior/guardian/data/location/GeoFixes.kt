package com.checkyoursenior.guardian.data.location

import android.location.Location
import com.checkyoursenior.contract.GeoFix

internal fun Location.toGeoFix(isStale: Boolean): GeoFix? {
    if (!hasAccuracy()) return null
    return GeoFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMetres = accuracy,
        epochMillis = time,
        altitudeMetres = if (hasAltitude()) altitude else null,
        provider = provider ?: "unknown",
        isStale = isStale,
    )
}

internal fun List<Location>.freshest(): Location? =
    maxWithOrNull(compareBy<Location> { it.time }.thenByDescending { it.accuracy })
