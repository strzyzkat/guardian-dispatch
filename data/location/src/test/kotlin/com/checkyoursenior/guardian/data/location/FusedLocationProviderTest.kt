package com.checkyoursenior.guardian.data.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.LocationManager
import com.checkyoursenior.contract.GeoFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class FusedLocationProviderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val shadowManager: ShadowLocationManager =
        shadowOf(context.getSystemService(LocationManager::class.java))
    private val app: ShadowApplication = shadowOf(context as Application)

    private val client = RecordingFusedClient()
    private val fixes = mutableListOf<GeoFix>()

    private fun provider(config: LocationConfig = LocationConfig()) =
        FusedLocationProvider(context, client, config)

    @Before
    fun grantAndEnable() {
        app.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowManager.setLocationEnabled(true)
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    @Test
    fun `a permitted device with location on is available`() {
        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Test
    fun `a declined permission is reported as declined`() {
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
    fun `the system toggle is read from the platform, because the fused client cannot answer it`() {
        shadowManager.setLocationEnabled(false)

        assertEquals(LocationAvailability.LOCATION_DISABLED, provider().availability())
    }

    @Test
    fun `from API 28 the toggle is the one the system reports, not the providers`() {
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowManager.setLocationEnabled(false)

        assertEquals(LocationAvailability.LOCATION_DISABLED, provider().availability())
    }

    @Test
    fun `a missing permission is reported before the toggle`() {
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
    fun `below API 28 the network provider alone is enough`() {
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)

        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Config(sdk = [26])
    @Test
    fun `below API 28 GNSS alone is enough, without asking about the network`() {
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)

        assertEquals(LocationAvailability.AVAILABLE, provider().availability())
    }

    @Test
    fun `the cached fix is answered when the task completes, and is marked stale`() {
        var answered: GeoFix? = null
        provider().requestLastKnown { answered = it }

        assertNull(answered)
        client.answerLastKnown(location(accuracyMetres = 14f))

        assertEquals(14f, answered!!.accuracyMetres, 0f)
        assertTrue(answered!!.isStale)
    }

    @Test
    fun `no cached fix answers null rather than never answering`() {
        var calls = 0
        var answered: GeoFix? = location().toGeoFix(isStale = true)
        provider().requestLastKnown {
            answered = it
            calls++
        }

        client.answerLastKnown(null)

        assertEquals(1, calls)
        assertNull(answered)
    }

    @Test
    fun `a cached fix with no accuracy is dropped, and reported as no fix`() {
        var answered: GeoFix? = location().toGeoFix(isStale = true)
        provider().requestLastKnown { answered = it }

        client.answerLastKnown(location(accuracyMetres = null))

        assertNull(answered)
    }

    @Test
    fun `the configured interval is what the client is asked for`() {
        provider(LocationConfig(updateIntervalNanos = 3_000_000_000L)).requestUpdates { fixes += it }

        assertEquals(listOf(3_000L), client.intervals)
    }

    @Test
    fun `a delivered fix reaches the caller, and is not stale`() {
        provider().requestUpdates { fixes += it }

        client.emit(location(accuracyMetres = 6f))

        assertEquals(6f, fixes.single().accuracyMetres, 0f)
        assertFalse(fixes.single().isStale)
    }

    @Test
    fun `a delivered fix with no accuracy is dropped rather than passed on`() {
        provider().requestUpdates { fixes += it }

        client.emit(location(accuracyMetres = null))

        assertTrue(fixes.isEmpty())
    }

    @Test
    fun `the production constructor builds its own client and still answers`() {
        val provider = FusedLocationProvider(context, android.os.Looper.getMainLooper())

        assertEquals(LocationAvailability.AVAILABLE, provider.availability())
    }

    @Test
    fun `cancelling reaches the client`() {
        provider().requestUpdates { fixes += it }.cancel()

        assertEquals(1, client.cancelCount)
        assertFalse(client.isSubscribed)
    }

    @Test
    fun `a permission revoked while subscribing does not throw at the alert`() {
        client.updatesFailWith = SecurityException("revoked mid-incident")

        val subscription = provider().requestUpdates { fixes += it }

        subscription.cancel()
        assertTrue("no fix can arrive from a subscription that was refused", fixes.isEmpty())
    }

    @Test
    fun `the refusal reaches the diagnostics seam`() {
        val provider = provider()
        client.updatesFailWith = SecurityException("revoked mid-incident")

        provider.requestUpdates { fixes += it }

        assertEquals("finding your location", provider.diagnosticName)
        assertTrue(
            "expected the revocation, got ${provider.diagnosticFailure}",
            provider.diagnosticFailure?.contains("revoked mid-incident") == true,
        )
    }

    @Test
    fun `a failed last-known task is recorded, and an empty one is not`() {
        val refused = provider()
        refused.requestLastKnown { }
        client.failLastKnown(IllegalStateException("GMS is having a bad day"))
        assertTrue(
            "expected the task failure, got ${refused.diagnosticFailure}",
            refused.diagnosticFailure?.contains("bad day") == true,
        )

        val empty = provider()
        empty.requestLastKnown { }
        client.answerLastKnown(null)
        assertNull("no cached fix is not a refusal", empty.diagnosticFailure)
    }

    @Test
    fun `a permission revoked while reading the cached fix answers rather than throwing`() {
        client.lastKnownFailWith = SecurityException("revoked before the cached read")
        val answers = mutableListOf<GeoFix?>()
        val provider = provider()

        provider.requestLastKnown { answers += it }

        assertEquals(listOf<GeoFix?>(null), answers)
        assertTrue(
            "expected the revocation, got ${provider.diagnosticFailure}",
            provider.diagnosticFailure?.contains("revoked before the cached read") == true,
        )
    }
}
