package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.data.persistence.trace.ImutTraceWriter
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer
import com.checkyoursenior.guardian.model.trace.Imut
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutHeader
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IncidentTracesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val alertScope = TestScope(StandardTestDispatcher())
    private var wallMillis = 1_769_000_000_000L

    private val snapshots = GuardianIncidentSnapshots(
        locator = IncidentLocator(ScriptedLocationProvider(), scheduler),
        vitals = IncidentVitals(ScriptedVitalsRepository(), alertScope),
        battery = FixedBatteryLevelReader(),
        deviceProfile = FixedDeviceProfile(),
        timeSource = clock,
        wallClock = { wallMillis },
    )
    private val history = RecordingIncidentHistory()

    private lateinit var root: File
    private lateinit var store: TraceFileStore
    private lateinit var subject: StoredIncidentTraces

    private fun build() {
        root = folder.root.resolve("traces")
        store = TraceFileStore(root, ImutTraceWriter(), { wallMillis })
        subject = StoredIncidentTraces(
            store = store,
            history = history,
            snapshots = snapshots,
            wallClock = { wallMillis },
            generator = GENERATOR,
            scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher()),
        )
    }

    @Test
    fun `a confirmed fall that is dispatched produces a parseable imut on disk`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())

        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)

        val trace = store.traces()!!.single()
        assertTrue("the corpus was empty in the product until this item", trace.name.endsWith(".imut"))
        val lines = trace.readLines()
        assertTrue(lines.first().startsWith("#!imut/1 "))
        val header = Imut.decodeHeader(lines.first().removePrefix("#!imut/1 "))
        assertEquals(ID, header.id)
        assertEquals(ImutClass.FALL, header.traceClass)
        assertEquals(GENERATOR, header.generator)
        assertEquals(listOf("-1000000000", "0", "1000000000"), lines.drop(1).map { it.substringBefore(',') })
    }

    @Test
    fun `the trace is written only when the countdown has said what the incident was`() {
        build()

        subject.onFallConfirmed(ID, fall(), capture())

        assertEquals("nothing on disk until an outcome exists", emptyList<File>(), store.traces())
    }

    @Test
    fun `the path is linked to the incident, on the row and on the live snapshot`() {
        build()
        snapshots.onFallConfirmed(ID, fall())
        subject.onFallConfirmed(ID, fall(), capture())

        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)

        val written = store.traces()!!.single()
        assertEquals(listOf(ID to written.absolutePath), history.attachedTraces)
        assertEquals(
            "so that the retraction's own row is written linked rather than unlinked",
            written.absolutePath,
            runBlocking { snapshots.snapshotFor(ID) }?.tracePath,
        )
    }

    @Test
    fun `a retraction rewrites the class and supersedes the file that said FALL`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)
        val dispatched = store.traces()!!.single()
        wallMillis += 1_000

        subject.onOutcome(ID, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)

        val corrected = store.traces()!!.single()
        assertFalse("one incident, one fixture", dispatched.exists())
        assertEquals(ImutClass.FALSE_POSITIVE, headerOf(corrected).traceClass)
        assertEquals(ImutOutcome.NO_ALARM, headerOf(corrected).expect.outcome)
        assertEquals(
            "and the row follows the file it points at",
            listOf(ID to dispatched.absolutePath, ID to corrected.absolutePath),
            history.attachedTraces,
        )
    }

    @Test
    fun `a cancellation nobody has answered for writes one unknown trace`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())

        subject.onOutcome(ID, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(ImutClass.UNKNOWN, headerOf(store.traces()!!.single()).traceClass)
    }

    @Test
    fun `an answer rewrites the cancelled trace rather than adding one`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)
        wallMillis += 1_000

        subject.onFalseAlarmAnswer(ID, FalseAlarmAnswer.FALSE_ALARM)

        assertEquals(ImutClass.FALSE_POSITIVE, headerOf(store.traces()!!.single()).traceClass)
    }

    @Test
    fun `a person who says they did fall leaves the corpus a fall`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)
        wallMillis += 1_000

        subject.onFalseAlarmAnswer(ID, FalseAlarmAnswer.REAL_FALL)

        assertEquals(ImutClass.FALL, headerOf(store.traces()!!.single()).traceClass)
    }

    @Test
    fun `an unanswered question writes nothing a second time`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)
        val written = store.traces()!!.single()
        wallMillis += 1_000

        subject.onFalseAlarmAnswer(ID, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(listOf(written), store.traces())
    }

    @Test
    fun `a second answer cannot rewrite an incident that has already been answered for`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)
        subject.onFalseAlarmAnswer(ID, FalseAlarmAnswer.FALSE_ALARM)
        val answered = store.traces()!!.single()
        wallMillis += 1_000

        subject.onFalseAlarmAnswer(ID, FalseAlarmAnswer.REAL_FALL)

        assertEquals(listOf(answered), store.traces())
    }

    @Test
    fun `the window is held for the retract minutes and released when they close`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)
        wallMillis += 1_000

        subject.onClosed(ID)
        subject.onOutcome(ID, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(
            "a tap after the open window cannot rewrite a trace, so nothing new is written",
            1,
            store.traces()!!.size,
        )
    }

    @Test
    fun `an outcome that ends the incident releases the window without waiting for onClosed`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)
        subject.onOutcome(ID, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)
        val retracted = store.traces()
        wallMillis += 1_000

        subject.onOutcome(ID, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(retracted, store.traces())
    }

    @Test
    fun `a refused second fall does not evict the live incident's window`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onFallConfirmed(SECOND_ID, fall(), capture())

        subject.onOutcome(SECOND_ID, IncidentOutcome.REFUSED, FalseAlarmAnswer.NOT_ASKED)
        wallMillis += 1_000
        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(2, store.traces()!!.size)
        assertEquals(setOf(ID, SECOND_ID), store.traces()!!.map { headerOf(it).id }.toSet())
    }

    @Test
    fun `an outcome for an incident nothing is holding writes nothing`() {
        build()

        subject.onOutcome("incident-nobody-armed", IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(emptyList<File>(), store.traces())
        assertEquals(emptyList<Pair<String, String?>>(), history.attachedTraces)
    }

    @Test
    fun `re-arming the same incident replaces its window rather than holding two`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onFallConfirmed(ID, fall(), capture(samples = LATER_SAMPLES))

        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)

        assertEquals(1, store.traces()!!.size)
        assertEquals(LATER_SAMPLES.size, store.traces()!!.single().readLines().size - 1)
    }

    @Test
    fun `a suppressed drop is dumped and its row points at the dump`() {
        build()

        subject.onSuppressedDrop(ID, drop(), capture())

        val trace = store.traces()!!.single()
        assertEquals(ImutClass.DROP, headerOf(trace).traceClass)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, headerOf(trace).expect.reason)
        assertEquals(
            listOf(RecordingIncidentHistory.SuppressedDrop(drop(), wallMillis, trace.absolutePath)),
            history.suppressedDrops,
        )
    }

    @Test
    fun `a drop's rejection instant is read before the write, not after it`() {
        build()
        val atRejection = wallMillis

        subject.onSuppressedDrop(ID, drop(), capture())
        wallMillis += 60_000

        assertEquals(atRejection, history.suppressedDrops.single().rejectedAtEpochMillis)
    }

    @Test
    fun `a dump that never reached disk still records the rejection, with no path`() {
        root = folder.newFile("traces-is-a-file")
        store = TraceFileStore(root, ImutTraceWriter(), { wallMillis })
        subject = StoredIncidentTraces(
            store, history, snapshots, { wallMillis }, GENERATOR,
            CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher()),
        )

        subject.onSuppressedDrop(ID, drop(), capture())

        assertEquals(1, history.suppressedDrops.size)
        assertNull(history.suppressedDrops.single().tracePath)
    }

    @Test
    fun `a dump that failed clears the link rather than leaving a stale one`() {
        build()
        subject.onFallConfirmed(ID, fall(), capture())
        subject.onOutcome(ID, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)
        val dispatched = store.traces()!!.single()
        wallMillis += 1_000
        File(root, "$wallMillis-${ID.replace('-', '_')}.imut").mkdirs()

        subject.onOutcome(ID, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)

        assertTrue("the trace the corpus already had is untouched", dispatched.exists())
        assertEquals(listOf(ID to dispatched.absolutePath, ID to null), history.attachedTraces)
    }

    private fun headerOf(trace: File): ImutHeader =
        Imut.decodeHeader(trace.readLines().first().removePrefix("#!imut/1 "))

    private fun capture(samples: List<ImuSample> = SAMPLES) = TraceCapture(
        samples = samples,
        profile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
        sensitivityProfile = SensitivityProfile.BALANCED,
        achievedRateHz = 201f,
    )

    private fun fall(): FallVerdict = verdict(isFall = true, impactAtNanos = IMPACT_NANOS)

    private fun drop(): FallVerdict = verdict(
        isFall = false,
        reason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP,
        impactAtNanos = IMPACT_NANOS,
    )

    private companion object {
        const val ID = "incident-1"
        const val SECOND_ID = "incident-2"
        const val GENERATOR = "guardian-app/test"
        const val IMPACT_NANOS = 60_000_000_000L

        val SAMPLES = listOf(
            ImuSample(IMPACT_NANOS - 1_000_000_000L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f),
            ImuSample(IMPACT_NANOS, SensorChannel.ACCELEROMETER, 0f, 0f, 41.2f),
            ImuSample(IMPACT_NANOS + 1_000_000_000L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f),
        )

        val LATER_SAMPLES = listOf(ImuSample(IMPACT_NANOS, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f))
    }
}
