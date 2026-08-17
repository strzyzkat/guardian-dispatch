package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.data.health.HealthConnectVitalsRepository
import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.data.health.VitalsConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VitalsModuleTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `the config is the one the vitals reader states`() {
        assertEquals(VitalsConfig(), VitalsModule.vitalsConfig())
    }

    @Test
    fun `the vitals seam is the same object the diagnostics set gets`() {
        val repository = VitalsModule.healthConnectVitalsRepository(context, VitalsModule.vitalsConfig())

        assertSame(repository, VitalsModule.vitalsRepository(repository))
        assertSame(repository, DiagnosticsComponentsModule.vitalsDiagnostics(repository))
    }

    @Test
    fun `a device with no Health Connect answers rather than throwing`() = runTest {
        val repository = VitalsModule.healthConnectVitalsRepository(context, VitalsModule.vitalsConfig())

        assertEquals(VitalsAvailability.NOT_INSTALLED, repository.availability())

        val snapshot = repository.read(1_700_000_000_000L)
        assertEquals(false, snapshot.available)
        assertEquals(HealthConnectVitalsRepository.NOT_INSTALLED, snapshot.unavailableReason)
    }

    @Test
    fun `the injected config reaches the repository, and not a default`() {
        val config = VitalsConfig(readTimeoutMillis = 1L, heartRateWindowMillis = 7L)

        val repository = VitalsModule.healthConnectVitalsRepository(context, config)

        assertSame(config, (repository as HealthConnectVitalsRepository).config)
    }
}
