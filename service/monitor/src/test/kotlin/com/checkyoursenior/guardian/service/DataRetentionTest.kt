package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.trace.ImutTraceWriter
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.data.persistence.trace.TraceStoreLimits
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutDevice
import com.checkyoursenior.guardian.model.trace.ImutExpectation
import com.checkyoursenior.guardian.model.trace.ImutHeader
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DataRetentionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var wallMillis = NOW

    private val repository = RecordingRetentionRepository()

    private lateinit var root: File
    private lateinit var traces: TraceFileStore

    private fun retention(): GuardianDataRetention {
        root = folder.root.resolve("traces")
        traces = TraceFileStore(root, ImutTraceWriter(), { wallMillis })
        return GuardianDataRetention(repository, traces, { wallMillis })
    }

    @Test
    fun `the sweep reaches the database, with the instant it read once`() = runTest {
        val subject = retention()

        subject.sweep()

        assertEquals(listOf(NOW), repository.sweptAt)
    }

    @Test
    fun `a trace past ninety days goes even though no new trace was written`() = runTest {
        val subject = retention()
        val old = requireNotNull(traces.write("inc_old", SAMPLES, header()))
        wallMillis += TraceStoreLimits().maxAgeMillis + 1

        val swept = subject.sweep()

        assertFalse("ninety days is a promise, not a side effect of writing", old.exists())
        assertEquals(1, swept.traces)
        assertEquals(emptyList<File>(), traces.traces())
    }

    @Test
    fun `the sweep reports both halves`() = runTest {
        repository.rowsToRemove = 3
        val subject = retention()
        traces.write("inc_old", SAMPLES, header())
        wallMillis += TraceStoreLimits().maxAgeMillis + 1

        assertEquals(RetentionSweep(rows = 3, traces = 1), subject.sweep())
    }

    @Test
    fun `a database that cannot be opened still costs the traces nothing`() = runTest {
        repository.rowsToRemove = null
        val subject = retention()
        traces.write("inc_old", SAMPLES, header())
        wallMillis += TraceStoreLimits().maxAgeMillis + 1

        val swept = subject.sweep()

        assertNull("a sweep that could not run is not a sweep that removed nothing", swept.rows)
        assertEquals(1, swept.traces)
    }

    @Test
    fun `a sweep that removed nothing and a sweep that could not run are different answers`() =
        runTest {
            val subject = retention()

            repository.rowsToRemove = 0
            assertEquals("nothing was old enough", 0, subject.sweep().rows)

            repository.rowsToRemove = null
            assertNull("the database refused", subject.sweep().rows)
        }

    @Test
    fun `a sweep that could not run is on the diagnostics screen, not only in the log`() = runTest {
        val subject = retention()
        repository.rowsToRemove = null

        subject.sweep()

        assertEquals("deleting old data", subject.diagnosticName)
        assertTrue(
            "expected the incident database named: ${subject.diagnosticFailure}",
            subject.diagnosticFailure.orEmpty().contains("the stored incidents"),
        )
    }

    @Test
    fun `R23 a sweep that completed clears the failure it recorded`() = runTest {
        val subject = retention()
        repository.rowsToRemove = null
        subject.sweep()

        repository.rowsToRemove = 0
        subject.sweep()

        assertNull(subject.diagnosticFailure)
    }

    @Test
    fun `an unreadable trace directory reaches the diagnostics screen too, not only the database`() =
        runTest {
            root = folder.root.resolve("traces-is-a-file")
            root.writeText("something that is not a directory")
            val subject = GuardianDataRetention(
                repository,
                TraceFileStore(root, ImutTraceWriter(), { wallMillis }),
                { wallMillis },
            )

            val swept = subject.sweep()

            assertNull("0 pruned and 'I never looked' are different answers", swept.traces)
            assertTrue(
                "expected the traces named: ${subject.diagnosticFailure}",
                subject.diagnosticFailure.orEmpty().contains("the movement traces"),
            )
        }

    @Test
    fun `the inert default sweeps nothing and says so`() = runTest {
        assertEquals(RetentionSweep.NOTHING, DataRetention.None.sweep())
        assertNull(RetentionSweep.NOTHING.rows)
        assertNull(RetentionSweep.NOTHING.traces)
    }

    @Test
    fun `nothing is removed before its time`() = runTest {
        val subject = retention()
        val fresh = requireNotNull(traces.write("inc_fresh", SAMPLES, header()))

        val swept = subject.sweep()

        assertTrue(fresh.exists())
        assertEquals(0, swept.traces)
    }

    private class RecordingRetentionRepository : IncidentRepository by IncidentRepository.None {
        val sweptAt = mutableListOf<Long>()

        var rowsToRemove: Int? = 0

        override suspend fun sweepRetention(nowEpochMillis: Long): Int? {
            sweptAt += nowEpochMillis
            return rowsToRemove
        }
    }

    private companion object {
        const val NOW = 1_769_000_000_000L

        val SAMPLES = listOf(ImuSample(0, SensorChannel.ACCELEROMETER, 0f, 0f, 9.80665f))

        fun header() = ImutHeader(
            id = "test",
            label = "TEST",
            traceClass = ImutClass.UNKNOWN,
            generator = "guardian-app/test",
            contract = "1.0.0",
            t0Nanos = 0,
            durationNanos = 0,
            channels = listOf(SensorChannel.ACCELEROMETER),
            device = ImutDevice("test-device", emptyList()),
            expect = ImutExpectation(ImutOutcome.NO_ALARM, SuppressionReason.NO_FREEFALL),
        )
    }
}
