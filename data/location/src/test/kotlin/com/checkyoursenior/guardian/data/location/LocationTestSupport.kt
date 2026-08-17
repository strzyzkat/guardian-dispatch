package com.checkyoursenior.guardian.data.location

import android.location.Location
import android.location.LocationManager

internal fun location(
    provider: String = LocationManager.GPS_PROVIDER,
    latitude: Double = 52.2297,
    longitude: Double = 21.0122,
    accuracyMetres: Float? = 12f,
    timeMillis: Long = 1_700_000_000_000L,
    altitudeMetres: Double? = null,
): Location = Location(provider).apply {
    this.latitude = latitude
    this.longitude = longitude
    this.time = timeMillis
    accuracyMetres?.let { accuracy = it }
    altitudeMetres?.let { altitude = it }
}
