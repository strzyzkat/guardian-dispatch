package com.checkyoursenior.guardian.service

import android.Manifest
import android.app.Application
import android.location.LocationManager
import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.guardian.data.location.LocationAvailability
import com.checkyoursenior.guardian.data.location.LocationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocationModuleTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun grantAndEnable() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(context.getSystemService(LocationManager::class.java))
            .setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    @Test
    fun `the config is the one the locator states`() {
        assertEquals(LocationConfig(), LocationModule.locationConfig())
    }

    @Test
    fun `the provider is a real one and answers for this device`() {
        val provider = LocationModule.diagnosedLocationProvider(context, LocationModule.locationConfig())

        assertEquals(LocationAvailability.AVAILABLE, provider.availability())
    }

    @Test
    fun `one config reaches the locator`() {
        val config = LocationConfig(refinementWindowNanos = 5_000_000_000L)
        val provider = LocationModule.diagnosedLocationProvider(context, config)
        val scheduler = RecordingScheduler()

        val locator = LocationModule.incidentLocator(provider, scheduler, config)
        locator.start("incident-1") { }
        locator.beginRefinementWindow("incident-1")

        assertEquals(listOf(5_000_000_000L), scheduler.delays)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `and the same config reaches the provider`() {
        val config = LocationConfig(updateIntervalNanos = 7_000_000_000L)

        LocationModule.diagnosedLocationProvider(context, config).requestUpdates { }

        val requests = shadowOf(context.getSystemService(LocationManager::class.java))
            .getLegacyLocationRequests(LocationManager.GPS_PROVIDER)
        assertEquals(7_000L, requests.single().intervalMillis)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `the locator reads the cached fix through the provider it was given`() {
        val provider = LocationModule.diagnosedLocationProvider(context, LocationModule.locationConfig())
        val locator = LocationModule.incidentLocator(provider, RecordingScheduler(), LocationModule.locationConfig())
        shadowOf(context.getSystemService(LocationManager::class.java))
            .setLastKnownLocation(LocationManager.GPS_PROVIDER, cachedFix())

        assertNull(locator.bestFix)
        locator.start("incident-1") { }

        assertNotNull(locator.bestFix)
        assertTrue("a cached fix is a stale one", locator.bestFix!!.isStale)
        assertEquals(11f, locator.bestFix!!.accuracyMetres, 0f)
    }

    private fun cachedFix() = android.location.Location(LocationManager.GPS_PROVIDER).apply {
        latitude = 52.2297
        longitude = 21.0122
        accuracy = 11f
        time = 1_700_000_000_000L
    }

    private class RecordingScheduler : Scheduler {
        val delays = mutableListOf<Long>()

        override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable {
            delays += delayNanos
            return Cancellable {}
        }

        override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable =
            Cancellable {}
    }
}
