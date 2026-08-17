package com.checkyoursenior.guardian.data.health

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class HealthConnectVitalsRepositoryTest {
    private val impact = 1_700_000_000_000L
    private val gateway = RecordingHealthConnectGateway()

    private fun repository(config: VitalsConfig = VitalsConfig()) =
        HealthConnectVitalsRepository(gateway, config)

    @Test
    fun `an installed and permitted provider is available`() = runTest {
        assertEquals(VitalsAvailability.AVAILABLE, repository().availability())
    }

    @Test
    fun `no provider is reported as such, and not as a denied permission`() = runTest {
        gateway.status = HealthConnectStatus.NOT_INSTALLED
        gateway.granted = emptySet()

        assertEquals(VitalsAvailability.NOT_INSTALLED, repository().availability())
    }

    @Test
    fun `an out-of-date provider is its own answer, because the user can fix it`() = runTest {
        gateway.status = HealthConnectStatus.UPDATE_REQUIRED

        assertEquals(VitalsAvailability.UPDATE_REQUIRED, repository().availability())
    }

    @Test
    fun `a skipped permission step is reported as denied`() = runTest {
        gateway.granted = emptySet()

        assertEquals(VitalsAvailability.PERMISSION_DENIED, repository().availability())
    }

    @Test
    fun `steps alone is not enough, because the headline is the heart rate`() = runTest {
        gateway.granted = setOf(HealthPermissions.STEPS)

        assertEquals(VitalsAvailability.PERMISSION_DENIED, repository().availability())
    }

    @Test
    fun `heart rate alone is enough`() = runTest {
        gateway.granted = setOf(HealthPermissions.HEART_RATE)

        assertEquals(VitalsAvailability.AVAILABLE, repository().availability())
    }

    @Test
    fun `a provider that never answers is unreachable, not uninstalled`() = runTest {
        gateway.answerDelayMillis = VitalsConfig.DEFAULT_READ_TIMEOUT_MILLIS + 1

        assertEquals(VitalsAvailability.UNREACHABLE, repository().availability())
    }

    @Test
    fun `a provider that throws is unreachable too, and says so`() = runTest {
        gateway.throwOnRead = IllegalStateException("the provider went away")
        val repository = repository()

        assertEquals(VitalsAvailability.UNREACHABLE, repository.availability())
        assertTrue(
            "expected the throw and not the timeout: ${repository.lastFailure}",
            repository.lastFailure!!.startsWith(HealthConnectVitalsRepository.THREW),
        )
    }

    @Test
    fun `the snapshot carries the readings either side of the impact and the step count`() = runTest {
        gateway.heartRate = listOf(
            HeartRateReading(impact - 60_000, 71),
            HeartRateReading(impact + 20_000, 126),
        )
        gateway.steps = 4_120L

        val snapshot = repository().read(impact)

        assertTrue(snapshot.available)
        assertNull(snapshot.unavailableReason)
        assertEquals(71, snapshot.heartRateBpmBefore)
        assertEquals(126, snapshot.heartRateBpmAfter)
        assertEquals(listOf(126), snapshot.heartRateSamplesAfter)
        assertEquals(4_120L, snapshot.stepsInPriorHour)
    }

    @Test
    fun `the windows are five minutes either side and the hour before`() = runTest {
        repository().read(impact)

        assertEquals(Instant.ofEpochMilli(impact - 300_000), gateway.heartRateWindow!!.start)
        assertEquals(Instant.ofEpochMilli(impact + 300_000), gateway.heartRateWindow!!.end)
        assertEquals(Instant.ofEpochMilli(impact - 3_600_000), gateway.stepsWindow!!.start)
        assertEquals(Instant.ofEpochMilli(impact), gateway.stepsWindow!!.end)
    }

    @Test
    fun `a declined step count costs one field and not the whole snapshot`() = runTest {
        gateway.granted = setOf(HealthPermissions.HEART_RATE)
        gateway.heartRate = listOf(HeartRateReading(impact + 5_000, 133))
        gateway.steps = 9_999L

        val snapshot = repository().read(impact)

        assertTrue(snapshot.available)
        assertEquals(133, snapshot.heartRateBpmAfter)
        assertNull(snapshot.stepsInPriorHour)
        assertFalse("the steps aggregate must not be asked for", gateway.log.contains("readSteps"))
    }

    @Test
    fun `no provider reads nothing and says why`() = runTest {
        gateway.status = HealthConnectStatus.NOT_INSTALLED

        val snapshot = repository().read(impact)

        assertFalse(snapshot.available)
        assertEquals(HealthConnectVitalsRepository.NOT_INSTALLED, snapshot.unavailableReason)
        assertEquals(listOf("status"), gateway.log)
    }

    @Test
    fun `an out-of-date provider reads nothing and says why`() = runTest {
        gateway.status = HealthConnectStatus.UPDATE_REQUIRED

        val snapshot = repository().read(impact)

        assertEquals(HealthConnectVitalsRepository.UPDATE_REQUIRED, snapshot.unavailableReason)
        assertEquals(listOf("status"), gateway.log)
    }

    @Test
    fun `a denied permission reads nothing and never touches the records`() = runTest {
        gateway.granted = emptySet()

        val snapshot = repository().read(impact)

        assertEquals(HealthConnectVitalsRepository.PERMISSION_DENIED, snapshot.unavailableReason)
        assertEquals(listOf("status", "grantedPermissions"), gateway.log)
    }

    @Test
    fun `a provider that never answers cannot delay the alert`() = runTest {
        gateway.answerDelayMillis = VitalsConfig.DEFAULT_READ_TIMEOUT_MILLIS + 1

        val snapshot = repository().read(impact)

        assertFalse(snapshot.available)
        assertEquals(HealthConnectVitalsRepository.TIMED_OUT, snapshot.unavailableReason)
    }

    @Test
    fun `a provider answering just inside the bound is still read`() = runTest {
        gateway.answerDelayMillis = 1L
        gateway.heartRate = listOf(HeartRateReading(impact + 1_000, 140))

        val snapshot = repository(VitalsConfig(readTimeoutMillis = 100L)).read(impact)

        assertTrue(snapshot.available)
        assertEquals(140, snapshot.heartRateBpmAfter)
    }

    @Test
    fun `a throwing provider is a snapshot, not an exception`() = runTest {
        gateway.throwOnRead = IllegalStateException("the provider went away")
        val repository = repository()

        val snapshot = repository.read(impact)

        assertFalse(snapshot.available)
        assertTrue(
            "expected the reason to name the failure: ${snapshot.unavailableReason}",
            snapshot.unavailableReason!!.startsWith(HealthConnectVitalsRepository.THREW),
        )
        assertNotNull(repository.lastFailure)
    }

    @Test
    fun `a permission withdrawn mid-call is a snapshot too`() = runTest {
        gateway.throwOnRead = SecurityException("READ_HEART_RATE was revoked")

        val snapshot = repository().read(impact)

        assertFalse(snapshot.available)
        assertTrue(snapshot.unavailableReason!!.startsWith(HealthConnectVitalsRepository.THREW))
    }

    @Test
    fun `an IO failure from the bound service is a snapshot as well`() = runTest {
        val repository = repository()
        val failing = object : HealthConnectGateway by gateway {
            override suspend fun grantedPermissions(): Set<String> = throw IOException("transport died")
        }

        val snapshot = HealthConnectVitalsRepository(failing).read(impact)

        assertFalse(snapshot.available)
        assertTrue(snapshot.unavailableReason!!.startsWith(HealthConnectVitalsRepository.THREW))
        assertNull("the untouched repository records nothing", repository.lastFailure)
    }

    @Test
    fun `an IO failure from the bound service leaves availability as an answer too`() = runTest {
        val failing = object : HealthConnectGateway by gateway {
            override suspend fun grantedPermissions(): Set<String> = throw IOException("transport died")
        }

        assertEquals(VitalsAvailability.UNREACHABLE, HealthConnectVitalsRepository(failing).availability())
    }

    @Test
    fun `nothing recorded in the window is an available snapshot with no readings`() = runTest {
        val snapshot = repository().read(impact)

        assertTrue(snapshot.available)
        assertNull(snapshot.heartRateBpmBefore)
        assertNull(snapshot.heartRateBpmAfter)
        assertTrue(snapshot.heartRateSamplesAfter.isEmpty())
    }

    @Test
    fun `the defaults are five minutes and prior hour`() {
        val config = VitalsConfig()

        assertEquals(300_000L, config.heartRateWindowMillis)
        assertEquals(3_600_000L, config.stepsWindowMillis)
        assertEquals(3_000L, config.readTimeoutMillis)
    }

    @Test
    fun `a config that could never produce a window is refused`() {
        assertThrows { VitalsConfig(heartRateWindowMillis = 0L) }
        assertThrows { VitalsConfig(stepsWindowMillis = -1L) }
        assertThrows { VitalsConfig(readTimeoutMillis = 0L) }
        assertThrows { VitalsWindow(Instant.ofEpochMilli(10), Instant.ofEpochMilli(9)) }
    }

    private fun assertThrows(body: () -> Unit) {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { body() }
    }
}
