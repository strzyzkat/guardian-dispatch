package com.checkyoursenior.guardian.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix

class PlatformLocationProvider(
    private val context: Context,
    private val looper: Looper,
    private val config: LocationConfig = LocationConfig(),
) : DiagnosedLocationProvider {
    private val manager: LocationManager = context.getSystemService(LocationManager::class.java)

    override fun availability(): LocationAvailability {
        if (installedProviders().isEmpty()) return LocationAvailability.NO_PROVIDER
        if (!hasPermission()) return LocationAvailability.PERMISSION_DENIED
        if (!isLocationEnabled()) return LocationAvailability.LOCATION_DISABLED
        return LocationAvailability.AVAILABLE
    }

    override fun coarseOnly(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun requestLastKnown(onResult: (GeoFix?) -> Unit) {
        val cached = try {
            installedProviders().mapNotNull { manager.getLastKnownLocation(it) }
        } catch (e: SecurityException) {
            lastFailure = "$LAST_KNOWN_REFUSED ($e)"
            emptyList()
        }
        onResult(cached.freshest()?.toGeoFix(isStale = true))
    }

    override fun requestUpdates(onFix: (GeoFix) -> Unit): Cancellable {
        val listener = FixDelegate(onFix)
        val enabled = installedProviders().filter { manager.isProviderEnabled(it) }
        try {
            enabled.forEach {
                manager.requestLocationUpdates(it, config.updateIntervalMillis, 0f, listener, looper)
            }
        } catch (e: SecurityException) {
            lastFailure = "$UPDATES_REFUSED ($e)"
        }
        return Cancellable { manager.removeUpdates(listener) }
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
            installedProviders().any { manager.isProviderEnabled(it) }
        }

    private fun installedProviders(): List<String> =
        POSITION_PROVIDERS.filter { it in manager.allProviders }

    internal class FixDelegate(private val onFix: (GeoFix) -> Unit) : LocationListener {
        override fun onLocationChanged(location: Location) {
            location.toGeoFix(isStale = false)?.let(onFix)
        }

        @Deprecated("Abstract below API 30, so it has to be here.")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) = Unit
    }

    private companion object {
        val POSITION_PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        const val LAST_KNOWN_REFUSED = "the system refused to hand over the last known position"
        const val UPDATES_REFUSED = "the system refused to start location updates"
    }
}
