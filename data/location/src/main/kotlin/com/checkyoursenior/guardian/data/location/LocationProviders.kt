package com.checkyoursenior.guardian.data.location

import android.content.Context
import android.os.Looper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

enum class LocationBackend { FUSED, PLATFORM }

fun interface GmsAvailability {
    fun isUsable(): Boolean

    companion object {
        fun of(context: Context): GmsAvailability = GmsAvailability {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }
    }
}

object LocationProviders {
    fun create(
        context: Context,
        looper: Looper,
        config: LocationConfig = LocationConfig(),
        gms: GmsAvailability = GmsAvailability.of(context),
    ): DiagnosedLocationProvider = when (backendFor(gms)) {
        LocationBackend.FUSED -> FusedLocationProvider(context, looper, config)
        LocationBackend.PLATFORM -> PlatformLocationProvider(context, looper, config)
    }

    fun backendFor(gms: GmsAvailability): LocationBackend =
        if (gms.isUsable()) LocationBackend.FUSED else LocationBackend.PLATFORM
}
