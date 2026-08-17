package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.RejectionRepository
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.toRecord
import com.checkyoursenior.guardian.data.persistence.entity.toRejectedCandidateEntity
import com.checkyoursenior.guardian.emergency.countdown.Refusal
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.toRecord
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GuardianDiagnosticsJournalTest {
    private val harness = EngineHostHarness()
    private val repository = ScriptedRejections()

    private val components = mutableSetOf<DiagnosedComponent>()

    private val refusedFalls = RefusedFallLog()

    private val incidents = ScriptedIncidents()

    private val journal get() =
        GuardianDiagnosticsJournal(harness.host, repository, incidents, components, refusedFalls)

    private fun component(name: String, failure: String?) = object : DiagnosedComponent {
        override val diagnosticName = name
        override val diagnosticFailure = failure
    }

    @After
    fun tearDown() = harness.tearDown()

    @Test
    fun `a Guardian that is not running says so rather than reporting zeroes`() = runBlocking {
        val snapshot = journal.snapshot()

        assertFalse("nothing was started", snapshot.running)
        assertNull("a stopped host measures no power", snapshot.power)
        assertTrue("and has no sensors to report on", snapshot.sensors.isEmpty())
    }

    @Test
    fun `a running Guardian reports the counters docs04 7 keeps`() = runBlocking {
        harness.startHost()

        val snapshot = journal.snapshot()

        assertTrue(snapshot.running)
        assertEquals(
            "the tier histogram is three tiers, always",
            SamplingTier.entries.toSet(),
            snapshot.power!!.tierNanos.keys,
        )
    }

    @Test
    fun `every counter the sensing layer keeps reaches the screen`() = runBlocking {
        val source = MeasuringSensorSource(
            sensingDiagnostics(
                samplesDelivered = 900_001L,
                batchingEnabled = false,
                outOfOrderCount = 17L,
                clockResyncCount = 3L,
                clockOffsetNanos = 4_000_000L,
                lastEscalationLatencyNanos = 62_000_000L,
                p95EscalationLatencyNanos = 210_000_000L,
                escalationsObserved = 11L,
                escalationsNotObserved = 2L,
            ),
        )
        harness.host = harness.newHost(sources = OneSourceFactory(source))
        harness.startHost()

        val sensing = journal.snapshot().sensing!!

        assertEquals(900_001L, sensing.samplesDelivered)
        assertFalse("a phone with no FIFO", sensing.batchingEnabled)
        assertEquals(17L, sensing.outOfOrderCount)
        assertEquals(3L, sensing.clockResyncCount)
        assertEquals(4_000_000L, sensing.clockOffsetNanos)
        assertEquals(62_000_000L, sensing.lastEscalationLatencyNanos)
        assertEquals(210_000_000L, sensing.p95EscalationLatencyNanos)
        assertEquals(11L, sensing.escalationsObserved)
        assertEquals(2L, sensing.escalationsNotObserved)
    }

    @Test
    fun `a clock offset from before the first sample is absent, not a measured zero`() = runBlocking {
        val source = MeasuringSensorSource(sensingDiagnostics(clockOffsetNanos = 0L, clockEstablished = false))
        harness.host = harness.newHost(sources = OneSourceFactory(source))
        harness.startHost()

        assertNull(journal.snapshot().sensing!!.clockOffsetNanos)
    }

    @Test
    fun `the engine's own words reach the screen`() = runBlocking {
        val engine = harness.startHost()
        val reason = "ACCELEROMETER: 50 % of the last 4000 samples arrived out of order, limit 10 %"

        harness.onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, reason, fatal = false)) }
        harness.settle()

        assertEquals(reason, journal.snapshot().diagnostic)
    }

    @Test
    fun `a new run does not report the previous run's sentence`() = runBlocking {
        val engine = harness.startHost()
        harness.onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, "something from last time", fatal = false)) }
        harness.settle()
        harness.stopHost()

        assertNull(journal.snapshot().diagnostic)
    }

    @Test
    fun `a confirmed fall that no countdown served reaches the screen`() = runBlocking {
        refusedFalls.record(
            RefusedFall(
                refusal = Refusal("fall-2", liveIncidentId = "fall-1", reason = RefusalReason.COUNTDOWN_LIVE),
                verdict = null,
            ),
        )

        val refused = journal.snapshot().refusedFalls.single()

        assertEquals("fall-2", refused.incidentId)
        assertEquals("fall-1", refused.liveIncidentId)
        assertEquals(RefusalReason.COUNTDOWN_LIVE, refused.reason)
        assertFalse("this one wrote no incidents row, so the screen is its only trace", refused.hasVerdict)
    }

    @Test
    fun `a refusal recorded before a restart is still on the screen after it`() = runBlocking {
        incidents.refused = listOf(refusedRow("fall-2", liveIncidentId = "fall-1"))

        val refused = journal.snapshot().refusedFalls.single()

        assertEquals("fall-2", refused.incidentId)
        assertEquals("fall-1", refused.liveIncidentId)
        assertTrue("a durable row is one that had its verdict", refused.hasVerdict)
    }

    @Test
    fun `a refusal reason this build does not know is unrecorded rather than guessed`() = runBlocking {
        incidents.refused = listOf(
            refusedRow("fall-2", liveIncidentId = "fall-1").copy(refusalReason = "SOME_LATER_REASON"),
        )

        assertNull(journal.snapshot().refusedFalls.single().reason)
    }

    @Test
    fun `a database that will not open is not an empty refusal list`() = runBlocking {
        incidents.refused = null

        val snapshot = journal.snapshot()

        assertTrue(snapshot.refusedFallsUnavailable)
        assertTrue(snapshot.refusedFalls.isEmpty())
    }

    @Test
    fun `a refusal whose durable write failed is still reported`() = runBlocking {
        incidents.refused = emptyList()
        refusedFalls.record(
            RefusedFall(
                refusal = Refusal("fall-2", liveIncidentId = "fall-1", reason = RefusalReason.COUNTDOWN_LIVE),
                verdict = verdict(isFall = true),
            ),
        )

        assertEquals(listOf("fall-2"), journal.snapshot().refusedFalls.map { it.incidentId })
    }

    @Test
    fun `a refusal that is already a row is not also drawn from memory`() = runBlocking {
        incidents.refused = listOf(refusedRow("fall-2", liveIncidentId = "fall-1"))
        refusedFalls.record(
            RefusedFall(
                refusal = Refusal("fall-2", liveIncidentId = "fall-1", reason = RefusalReason.COUNTDOWN_LIVE),
                verdict = verdict(isFall = true),
            ),
        )

        assertEquals(listOf("fall-2"), journal.snapshot().refusedFalls.map { it.incidentId })
    }

    @Test
    fun `a phone where nothing was refused reports nothing refused`() = runBlocking {
        assertTrue(journal.snapshot().refusedFalls.isEmpty())
    }

    @Test
    fun `the durable refusals read oldest first, so the newest is at the bottom`() = runBlocking {
        incidents.refused = listOf(
            refusedRow("fall-middle", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT + 1_000),
            refusedRow("fall-oldest", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT),
            refusedRow("fall-newest", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT + 2_000),
        )

        assertEquals(
            listOf("fall-oldest", "fall-middle", "fall-newest"),
            journal.snapshot().refusedFalls.map { it.incidentId },
        )
    }

    @Test
    fun `a refusal that exists only in memory is drawn after the durable ones`() = runBlocking {
        incidents.refused = listOf(
            refusedRow("fall-durable-old", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT),
            refusedRow("fall-durable-new", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT + 1_000),
        )
        refusedFalls.record(
            RefusedFall(
                refusal = Refusal("fall-in-memory", liveIncidentId = "live", reason = RefusalReason.COUNTDOWN_LIVE),
                verdict = null,
            ),
        )

        assertEquals(
            listOf("fall-durable-old", "fall-durable-new", "fall-in-memory"),
            journal.snapshot().refusedFalls.map { it.incidentId },
        )
    }

    @Test
    fun `the refusal query reads no more rows than the screen can draw`() = runBlocking {
        journal.snapshot()

        assertEquals(GuardianDiagnosticsJournal.MAX_REFUSED_FALLS_SHOWN, incidents.limitAsked)
    }

    @Test
    fun `the merged list is bounded at twenty, keeping the ones that exist nowhere else`() =
        runBlocking {
            incidents.refused = (1..GuardianDiagnosticsJournal.MAX_REFUSED_FALLS_SHOWN).map { n ->
                refusedRow("durable-$n", liveIncidentId = "live", refusedAtEpochMillis = REFUSED_AT + n)
            }
            repeat(3) { n ->
                refusedFalls.record(
                    RefusedFall(
                        refusal = Refusal("memory-$n", liveIncidentId = "live", reason = RefusalReason.COUNTDOWN_LIVE),
                        verdict = null,
                    ),
                )
            }

            val shown = journal.snapshot().refusedFalls.map { it.incidentId }

            assertEquals(GuardianDiagnosticsJournal.MAX_REFUSED_FALLS_SHOWN, shown.size)
            assertEquals(
                "the rows that exist nowhere else are the last to be dropped",
                listOf("memory-0", "memory-1", "memory-2"),
                shown.takeLast(3),
            )
            assertFalse(shown.contains("durable-1"))
            assertTrue(shown.contains("durable-${GuardianDiagnosticsJournal.MAX_REFUSED_FALLS_SHOWN}"))
        }

    @Test
    fun `a fall refused over an open retraction window says which reason it was`() = runBlocking {
        refusedFalls.record(
            RefusedFall(
                refusal = Refusal("fall-3", liveIncidentId = "fall-1", reason = RefusalReason.INCIDENT_OPEN),
                verdict = null,
            ),
        )

        assertEquals(RefusalReason.INCIDENT_OPEN, journal.snapshot().refusedFalls.single().reason)
    }

    @Test
    fun `the journal Hilt builds reads the log IncidentCollectors writes`() = runBlocking {
        harness.startHost()
        val shared = RefusedFallLog()
        val fromModule = PersistenceModule.diagnosticsJournal(harness.host, repository, emptySet(), incidents, shared)

        shared.record(
            RefusedFall(
                refusal = Refusal("fall-9", liveIncidentId = "fall-1", reason = RefusalReason.COUNTDOWN_LIVE),
                verdict = null,
            ),
        )

        assertEquals("fall-9", fromModule.snapshot().refusedFalls.single().incidentId)
    }

    @Test
    fun `an unmeasured stream arrives as absent, not as a block of noughts`() = runBlocking {
        harness.startHost()

        assertNull(journal.snapshot().sensing)
    }

    @Test
    fun `every channel docs03 1 names is reported, present or not`() = runBlocking {
        harness.startHost()

        val sensors = journal.snapshot().sensors

        assertEquals(
            listOf(SensorChannel.ACCELEROMETER, SensorChannel.GYROSCOPE, SensorChannel.PRESSURE),
            sensors.map { it.channel },
        )
    }

    @Test
    fun `an unmeasured rate arrives as unmeasured, not as nought`() = runBlocking {
        harness.startHost()

        val accelerometer = journal.snapshot().sensors.first { it.channel == SensorChannel.ACCELEROMETER }

        assertTrue("expected NaN, got ${accelerometer.achievedRateHz}", accelerometer.achievedRateHz.isNaN())
    }

    @Test
    fun `a phone with no barometer reports the barometer as absent`() = runBlocking {
        harness.host = harness.newHost(
            FakeSensorSourceFactory(FakeSensorSource(profileWithout(SensorChannel.PRESSURE))),
        )
        harness.startHost()

        val sensors = journal.snapshot().sensors

        assertFalse(sensors.first { it.channel == SensorChannel.PRESSURE }.present)
        assertTrue(sensors.first { it.channel == SensorChannel.ACCELEROMETER }.present)
    }

    @Test
    fun `the rate the hardware claims comes from the device profile`() = runBlocking {
        harness.startHost()

        val accelerometer = journal.snapshot().sensors.first { it.channel == SensorChannel.ACCELEROMETER }

        assertEquals(200f, accelerometer.maxRangeHz)
    }

    @Test
    fun `the last rejected candidates arrive with their reasons`() = runBlocking {
        repository.rows = listOf(
            rejection(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, at = 2_000L),
            rejection(SuppressionReason.NO_POSTURE_CHANGE, at = 1_000L),
        )

        val rejections = journal.snapshot().rejections

        assertEquals(
            listOf(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, SuppressionReason.NO_POSTURE_CHANGE),
            rejections.map { it.reason },
        )
        assertEquals(2_000L, rejections.first().rejectedAtEpochMillis)
    }

    @Test
    fun `a suppression reason this build does not know is not guessed at`() = runBlocking {
        repository.rows = listOf(rejection(null, at = 1_000L).copy(suppressionReason = "SLIPPED_ON_ICE"))

        assertNull(journal.snapshot().rejections.single().reason)
    }

    @Test
    fun `a database that will not open is said, not shown as an empty list`() = runBlocking {
        repository.rows = null

        val snapshot = journal.snapshot()

        assertTrue(snapshot.rejectionsUnavailable)
        assertTrue(snapshot.rejections.isEmpty())
    }

    @Test
    fun `an engine that has rejected nothing is not reported as broken`() = runBlocking {
        repository.rows = emptyList()

        assertFalse(journal.snapshot().rejectionsUnavailable)
    }

    @Test
    fun `the engine's own explanation line reaches the screen untouched`() = runBlocking {
        repository.rows = listOf(rejection(SuppressionReason.NO_FREEFALL, at = 1_000L))

        assertEquals("NO_FREEFALL", journal.snapshot().rejections.single().explanation)
    }

    private fun rejection(reason: SuppressionReason?, at: Long): RejectedCandidateEntity =
        verdict(isFall = false, reason = reason).toRejectedCandidateEntity(at)

    private fun refusedRow(
        id: String,
        liveIncidentId: String,
        reason: RefusalReason = RefusalReason.COUNTDOWN_LIVE,
        refusedAtEpochMillis: Long = REFUSED_AT,
    ) = IncidentEntity(
        incidentId = id,
        outcome = IncidentOutcome.REFUSED.name,
        detectedAtEpochMillis = refusedAtEpochMillis,
        impactEpochMillis = refusedAtEpochMillis,
        verdict = verdict(isFall = true).toRecord(),
        location = null,
        vitals = VitalsSnapshot(available = false).toRecord(),
        batteryPercent = 50,
        deviceProfileId = "profile",
        tracePath = null,
        liveIncidentId = liveIncidentId,
        refusalReason = reason.name,
    )

    private class ScriptedRejections : RejectionRepository {
        var rows: List<RejectedCandidateEntity>? = emptyList()

        override suspend fun newest(limit: Int): List<RejectedCandidateEntity>? = rows?.take(limit)
    }

    private class ScriptedIncidents : IncidentRepository by IncidentRepository.None {
        var refused: List<IncidentEntity>? = emptyList()

        var limitAsked: Int? = null

        override suspend fun newestWithOutcome(outcome: String, limit: Int): List<IncidentEntity>? {
            limitAsked = limit
            return refused
                ?.filter { it.outcome == outcome }
                ?.sortedByDescending { it.detectedAtEpochMillis }
                ?.take(limit)
        }
    }

    @Test
    fun `a component that has not failed is counted but not listed`() = runBlocking {
        components += component("the alarm sound", failure = null)

        val snapshot = journal.snapshot()

        assertEquals(emptyList<ComponentFailure>(), snapshot.failures)
        assertEquals("asked one, and it answered", 1, snapshot.componentsReporting)
    }

    @Test
    fun `a component that has failed is listed with its own words`() = runBlocking {
        components += component("the alarm sound", "IllegalStateException: AudioTrack would not open")

        val snapshot = journal.snapshot()

        assertEquals(
            listOf(ComponentFailure("the alarm sound", "IllegalStateException: AudioTrack would not open")),
            snapshot.failures,
        )
        assertEquals(1, snapshot.componentsReporting)
    }

    @Test
    fun `a journal with no components says so rather than reporting health`() = runBlocking {
        val snapshot = journal.snapshot()

        assertEquals(emptyList<ComponentFailure>(), snapshot.failures)
        assertEquals(0, snapshot.componentsReporting)
    }

    @Test
    fun `the failures come out in a stable order`() = runBlocking {
        components += component("the vibration", "no vibrator")
        components += component("finding your location", "permission refused")
        components += component("the alarm sound", "would not open")

        assertEquals(
            listOf("finding your location", "the alarm sound", "the vibration"),
            journal.snapshot().failures.map { it.component },
        )
    }

    @Test
    fun `only the components that failed are listed, and all of them are counted`() = runBlocking {
        components += component("the vibration", failure = null)
        components += component("the alarm sound", "would not open")
        components += component("the spoken prompt", failure = null)

        val snapshot = journal.snapshot()

        assertEquals(listOf("the alarm sound"), snapshot.failures.map { it.component })
        assertEquals(3, snapshot.componentsReporting)
    }

    @Test
    fun `a phone with no gyroscope reports the clamp it is running under`() = runBlocking {
        harness.profile = SensitivityProfile.FRAIL
        harness.host = harness.newHost(
            FakeSensorSourceFactory(FakeSensorSource(profileWithout(SensorChannel.GYROSCOPE))),
        )
        harness.startHost()

        val sensitivity = journal.snapshot().sensitivity!!

        assertEquals(SensitivityProfile.FRAIL, sensitivity.chosen)
        assertEquals(SensitivityProfile.BALANCED, sensitivity.effective)
        assertTrue("a clamp the screen would not draw", sensitivity.clamped)
    }

    @Test
    fun `a phone with a gyroscope runs what was chosen and reports no clamp`() = runBlocking {
        harness.profile = SensitivityProfile.FRAIL
        harness.startHost()

        val sensitivity = journal.snapshot().sensitivity!!

        assertEquals(SensitivityProfile.FRAIL, sensitivity.effective)
        assertFalse("nothing was overridden on this phone", sensitivity.clamped)
    }

    @Test
    fun `a stopped Guardian reports no sensitivity rather than a default`() = runBlocking {
        assertNull("a stopped host runs no detector", journal.snapshot().sensitivity)
    }

    private companion object {
        const val REFUSED_AT = 1_753_705_920_000L
    }
}
