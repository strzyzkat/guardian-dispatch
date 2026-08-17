package com.checkyoursenior.guardian.data.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import android.os.Looper
import com.checkyoursenior.contract.GeoFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowLocationManager

@RunWith(RobolectricTestRunner::class)
@Suppress("DEPRECATION")
class PlatformLocationProviderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager: LocationManager = context.getSystemService(LocationManager::class.java)
    private val shadowManager: ShadowLocationManager = shadowOf(manager)
    private val app: ShadowApplication = shadowOf(context as Application)

    private val fixes = mutableListOf<GeoFix>()

    private fun provider(config: LocationConfig = LocationConfig()) =
        PlatformLocationProvider(context, Looper.getMainLooper(), config)

    private fun deliver(fix: android.location.Location) {
        shadowManager.simulateLocation(LocationManager.GPS_PROVIDER, fix)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Before
    fun grantAndEnable() {
        app.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowManager.setLocationEnabled(true)
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
    }

    @Test
    fun `a permitted device with location on is available`() {
        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Test
    fun `a declined permission is reported as declined, not as a missing provider`() {
        app.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

        assertEquals(LocationAvailability.PERMISSION_DENIED, provider().availability())
    }

    @Test
    fun `coarse alone is degraded, not broken, so it is still available`() {
        app.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        app.grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Test
    fun `the system toggle being off is its own answer`() {
        shadowManager.setLocationEnabled(false)

        assertEquals(LocationAvailability.LOCATION_DISABLED, provider().availability())
    }

    @Test
    fun `a device with neither position provider installed reports no provider`() {
        shadowManager.removeProvider(LocationManager.GPS_PROVIDER)
        shadowManager.removeProvider(LocationManager.NETWORK_PROVIDER)

        assertEquals(LocationAvailability.NO_PROVIDER, provider().availability())
    }

    @Test
    fun `missing hardware is reported before a missing permission, because only one is fixable`() {
        shadowManager.removeProvider(LocationManager.GPS_PROVIDER)
        shadowManager.removeProvider(LocationManager.NETWORK_PROVIDER)
        app.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

        assertEquals(LocationAvailability.NO_PROVIDER, provider().availability())
    }

    @Test
    fun `a missing permission is reported before the toggle, for the same reason`() {
        app.denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowManager.setLocationEnabled(false)

        assertEquals(LocationAvailability.PERMISSION_DENIED, provider().availability())
    }

    @Config(sdk = [26])
    @Test
    fun `below API 28 the toggle is read off the providers themselves`() {
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)

        assertEquals(LocationAvailability.LOCATION_DISABLED, provider().availability())
    }

    @Config(sdk = [26])
    @Test
    fun `below API 28 one enabled provider is enough`() {
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, false)

        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Test
    fun `the cached fix is answered before the call returns, and marked stale`() {
        shadowManager.setLastKnownLocation(LocationManager.GPS_PROVIDER, location(accuracyMetres = 9f))
        var answered: GeoFix? = null
        var answeredSynchronously = false

        provider().requestLastKnown {
            answered = it
            answeredSynchronously = true
        }

        assertTrue(answeredSynchronously)
        assertEquals(9f, answered!!.accuracyMetres, 0f)
        assertTrue(answered!!.isStale)
    }

    @Test
    fun `both caches are read and the freshest wins`() {
        shadowManager.setLastKnownLocation(
            LocationManager.GPS_PROVIDER,
            location(provider = LocationManager.GPS_PROVIDER, accuracyMetres = 5f, timeMillis = 1_000L),
        )
        shadowManager.setLastKnownLocation(
            LocationManager.NETWORK_PROVIDER,
            location(provider = LocationManager.NETWORK_PROVIDER, accuracyMetres = 1_500f, timeMillis = 9_000L),
        )
        var answered: GeoFix? = null

        provider().requestLastKnown { answered = it }

        assertEquals("network", answered!!.provider)
    }

    @Test
    fun `nothing cached answers null rather than never answering`() {
        var calls = 0
        var answered: GeoFix? = location().toGeoFix(isStale = true)

        provider().requestLastKnown {
            answered = it
            calls++
        }

        assertEquals(1, calls)
        assertNull(answered)
    }

    @Config(shadows = [RefusingShadowLocationManager::class])
    @Test
    fun `a permission withdrawn between the check and the read is a value, not a throw`() {
        val provider = provider()
        var answered: GeoFix? = location().toGeoFix(isStale = true)

        provider.requestLastKnown { answered = it }

        assertNull(answered)
        assertNotNull(provider.lastFailure)
    }

    @Test
    fun `both enabled providers are subscribed, once, at the configured interval`() {
        provider(LocationConfig(updateIntervalNanos = 2_000_000_000L)).requestUpdates { fixes += it }

        assertEquals(1, shadowManager.getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size)
        assertEquals(1, shadowManager.getLocationUpdateListeners(LocationManager.NETWORK_PROVIDER).size)
        assertEquals(
            2_000L,
            shadowManager.getLegacyLocationRequests(LocationManager.GPS_PROVIDER).single().intervalMillis,
        )
    }

    @Test
    fun `a disabled provider is not subscribed to`() {
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)

        provider().requestUpdates { fixes += it }

        assertEquals(1, shadowManager.getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size)
        assertTrue(shadowManager.getLocationUpdateListeners(LocationManager.NETWORK_PROVIDER).isEmpty())
    }

    @Test
    fun `a delivered fix reaches the caller, and is not stale`() {
        provider().requestUpdates { fixes += it }

        deliver(location(accuracyMetres = 7f))

        assertEquals(7f, fixes.single().accuracyMetres, 0f)
        assertFalse(fixes.single().isStale)
    }

    @Test
    fun `a delivered fix with no accuracy is dropped rather than passed on`() {
        provider().requestUpdates { fixes += it }

        deliver(location(accuracyMetres = null))

        assertTrue(fixes.isEmpty())
    }

    @Test
    fun `cancelling removes the listener from every provider`() {
        val handle = provider().requestUpdates { fixes += it }

        handle.cancel()

        assertTrue(shadowManager.getRequestLocationUpdateListeners().isEmpty())
    }

    @Config(shadows = [RefusingShadowLocationManager::class])
    @Test
    fun `a permission withdrawn before the subscription is a value, not a throw`() {
        val provider = provider()

        val handle = provider.requestUpdates { fixes += it }
        handle.cancel()

        assertNotNull(provider.lastFailure)
        assertTrue(fixes.isEmpty())
    }

    @Test
    fun `the three callbacks that exist only for API 26 do nothing`() {
        val delegate = PlatformLocationProvider.FixDelegate { fixes += it }

        delegate.onStatusChanged(LocationManager.GPS_PROVIDER, 0, null)
        delegate.onProviderEnabled(LocationManager.GPS_PROVIDER)
        delegate.onProviderDisabled(LocationManager.GPS_PROVIDER)

        assertTrue("a status change is not a position", fixes.isEmpty())
    }

    @Test
    fun `a cancelled subscription delivers nothing further`() {
        provider().requestUpdates { fixes += it }.cancel()

        deliver(location())

        assertTrue(fixes.isEmpty())
    }
}
