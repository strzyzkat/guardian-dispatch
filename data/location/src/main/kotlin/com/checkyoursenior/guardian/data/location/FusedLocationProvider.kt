package com.checkyoursenior.guardian.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix

class FusedLocationProvider internal constructor(
    private val context: Context,
    private val client: FusedClient,
    private val config: LocationConfig = LocationConfig(),
) : DiagnosedLocationProvider {
    constructor(
        context: Context,
        looper: Looper,
        config: LocationConfig = LocationConfig(),
    ) : this(context, GmsFusedClient(context, looper), config)

    private val manager: LocationManager = context.getSystemService(LocationManager::class.java)

    override fun availability(): LocationAvailability = when {
        !hasPermission() -> LocationAvailability.PERMISSION_DENIED
        !isLocationEnabled() -> LocationAvailability.LOCATION_DISABLED
        else -> LocationAvailability.AVAILABLE
    }

    override fun coarseOnly(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun requestLastKnown(onResult: (GeoFix?) -> Unit) {
        try {
            client.requestLastKnown { location, error ->
                if (error != null) lastFailure = "$LAST_KNOWN_REFUSED ($error)"
                onResult(location?.toGeoFix(isStale = true))
            }
        } catch (e: SecurityException) {
            lastFailure = "$LAST_KNOWN_REVOKED ($e)"
            onResult(null)
        }
    }

    override fun requestUpdates(onFix: (GeoFix) -> Unit): Cancellable =
        try {
            client.requestUpdates(config.updateIntervalMillis) { location ->
                location.toGeoFix(isStale = false)?.let(onFix)
            }
        } catch (e: SecurityException) {
            lastFailure = "$UPDATES_REFUSED ($e)"
            Cancellable {}
        }

    var lastFailure: String? = null
        private set

    override val diagnosticName: String = "finding your location"

    override val diagnosticFailure: String?
        get() = lastFailure

    private fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun isLocationEnabled(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }

    private companion object {
        const val LAST_KNOWN_REFUSED = "Play services refused the last-known position"
        const val UPDATES_REFUSED = "location permission was revoked while starting fix updates"
        const val LAST_KNOWN_REVOKED = "location permission was revoked while reading the last position"
    }
}
