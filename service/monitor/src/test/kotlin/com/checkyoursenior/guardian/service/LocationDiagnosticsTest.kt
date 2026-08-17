package com.checkyoursenior.guardian.service

import android.os.Looper
import com.checkyoursenior.guardian.data.location.DiagnosedLocationProvider
import com.checkyoursenior.guardian.data.location.FusedLocationProvider
import com.checkyoursenior.guardian.data.location.LocationConfig
import com.checkyoursenior.guardian.data.location.LocationProviders
import com.checkyoursenior.guardian.data.location.PlatformLocationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LocationDiagnosticsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `the locator and the diagnostics set get the same provider`() {
        val concrete = LocationModule.diagnosedLocationProvider(context, LocationConfig())

        assertSame(concrete, LocationModule.locationProvider(concrete))
        assertSame(concrete, DiagnosticsComponentsModule.locationDiagnostics(concrete))
    }

    @Test
    fun `both backends can be bound, whichever this device resolved to`() {
        val fused: DiagnosedLocationProvider = FusedLocationProvider(context, Looper.getMainLooper())
        val platform: DiagnosedLocationProvider = PlatformLocationProvider(context, Looper.getMainLooper())

        assertEquals("finding your location", fused.diagnosticName)
        assertEquals("finding your location", platform.diagnosticName)
    }

    @Test
    fun `the two backends are one row, not two`() {
        val fromFactory = LocationProviders.create(context, Looper.getMainLooper())

        assertEquals("finding your location", fromFactory.diagnosticName)
    }

    @Test
    fun `a provider that was never refused reports nothing`() {
        val provider = LocationModule.diagnosedLocationProvider(context, LocationConfig())

        assertTrue("a fresh provider has no failure", provider.diagnosticFailure == null)
    }
}
