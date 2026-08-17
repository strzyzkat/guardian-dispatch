package com.checkyoursenior.guardian.data.location

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLocationManager

@Implements(LocationManager::class)
class RefusingShadowLocationManager : ShadowLocationManager() {
    @Implementation
    public override fun getLastKnownLocation(provider: String): Location? =
        throw SecurityException("$provider: ACCESS_FINE_LOCATION was revoked")

    @Implementation
    public override fun requestLocationUpdates(
        provider: String,
        minTimeMillis: Long,
        minDistanceMetres: Float,
        listener: LocationListener,
        looper: Looper?,
    ): Unit = throw SecurityException("$provider: ACCESS_FINE_LOCATION was revoked")
}
