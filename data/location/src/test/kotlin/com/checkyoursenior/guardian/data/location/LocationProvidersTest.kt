package com.checkyoursenior.guardian.data.location

import android.content.Context
import android.location.LocationManager
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocationProvidersTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `Play services present means the fused provider`() {
        assertEquals(LocationBackend.FUSED, LocationProviders.backendFor { true })
    }

    @Test
    fun `Play services absent means the platform provider — not no provider at all`() {
        assertEquals(LocationBackend.PLATFORM, LocationProviders.backendFor { false })
    }

    @Test
    fun `a device without Play services is built the LocationManager way`() {
        val provider = LocationProviders.create(context, Looper.getMainLooper(), gms = { false })

        assertTrue(provider is PlatformLocationProvider)
    }

    @Test
    fun `a device with Play services is built the fused way`() {
        val provider = LocationProviders.create(context, Looper.getMainLooper(), gms = { true })

        assertTrue(provider is FusedLocationProvider)
    }

    @Test
    fun `the config reaches the provider that was built, and not a default`() {
        shadowOf(context.getSystemService(LocationManager::class.java))
            .setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val config = LocationConfig(updateIntervalNanos = 4_000_000_000L)

        LocationProviders
            .create(context, Looper.getMainLooper(), config, gms = { false })
            .requestUpdates { }

        @Suppress("DEPRECATION")
        val requests = shadowOf(context.getSystemService(LocationManager::class.java))
            .getLegacyLocationRequests(LocationManager.GPS_PROVIDER)
        assertEquals(4_000L, requests.single().intervalMillis)
    }

    @Test
    fun `the real check answers false where there is no Play services, which is this lane`() {
        assertFalse(GmsAvailability.of(context).isUsable())
    }
}
