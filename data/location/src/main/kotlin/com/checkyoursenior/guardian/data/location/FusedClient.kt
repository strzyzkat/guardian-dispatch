package com.checkyoursenior.guardian.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.checkyoursenior.contract.Cancellable
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

internal interface FusedClient {
    fun requestLastKnown(onResult: (Location?, Throwable?) -> Unit)

    fun requestUpdates(intervalMillis: Long, onFix: (Location) -> Unit): Cancellable
}

internal class GmsFusedClient(context: Context, private val looper: Looper) : FusedClient {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    override fun requestLastKnown(onResult: (Location?, Throwable?) -> Unit) {
        client.lastLocation
            .addOnSuccessListener { onResult(it, null) }
            .addOnFailureListener { onResult(null, it) }
    }

    @SuppressLint("MissingPermission")
    override fun requestUpdates(intervalMillis: Long, onFix: (Location) -> Unit): Cancellable {
        val callback = FixCallback(onFix)
        client.requestLocationUpdates(fixRequest(intervalMillis), callback, looper)
        return Cancellable { client.removeLocationUpdates(callback) }
    }

    internal fun fixRequest(intervalMillis: Long): LocationRequest =
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis).build()

    internal class FixCallback(private val onFix: (Location) -> Unit) : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(onFix)
        }
    }
}
