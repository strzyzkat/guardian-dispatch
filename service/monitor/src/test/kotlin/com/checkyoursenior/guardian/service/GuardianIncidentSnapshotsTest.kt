package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuardianIncidentSnapshotsTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val locationProvider = ScriptedLocationProvider()
    private val locator = IncidentLocator(locationProvider, scheduler)
    private val vitalsRepository = ScriptedVitalsRepository()
    private val alertScope = TestScope(StandardTestDispatcher())
    private val vitals = IncidentVitals(vitalsRepository, alertScope)
    private val battery = FixedBatteryLevelReader()

    private var wallMillis = WALL_CLOCK_MILLIS

    private val subject = GuardianIncidentSnapshots(
        locator = locator,
        vitals = vitals,
        battery = battery,
        deviceProfile = FixedDeviceProfile(),
        timeSource = clock,
        wallClock = { wallMillis },
    )

    private fun snapshot(id: String) = runBlocking { subject.snapshotFor(id) }

    @Test
    fun `an incident nobody has confirmed has no snapshot`() {
        assertNull(snapshot("incident-1"))
    }

    @Test
    fun `an incident id that does not match the live one has no snapshot either`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))

        assertNull(snapshot("incident-2"))
    }

    @Test
    fun `the snapshot carries the verdict the engine reached`() {
        val fall = verdict(isFall = true)
        subject.onFallConfirmed("incident-1", fall)

        assertEquals(fall, snapshot("incident-1")?.verdict)
    }

    @Test
    fun `the impact instant is the wall-clock moment of the impact, not of the verdict`() {
        clock.advanceBySeconds(5.0)
        val fall = verdict(isFall = true, impactAtNanos = clock.nowNanos() - 2_000_000_000L)

        subject.onFallConfirmed("incident-1", fall)

        assertEquals(WALL_CLOCK_MILLIS - 2_000L, snapshot("incident-1")?.impactEpochMillis)
    }

    @Test
    fun `the impact instant is fixed at the fall and does not drift with the countdown`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        val atFall = snapshot("incident-1")?.impactEpochMillis

        clock.advanceBySeconds(30.0)
        wallMillis += 30_000L

        assertEquals(atFall, snapshot("incident-1")?.impactEpochMillis)
    }

    @Test
    fun `a slump has no impact peak, and the verdict's own moment is the best answer`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true, impactAtNanos = NO_IMPACT))

        assertEquals(WALL_CLOCK_MILLIS, snapshot("incident-1")?.impactEpochMillis)
    }

    @Test
    fun `the fix is whatever the locator has by the time the alert is composed`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        locator.start("incident-1") { }
        locationProvider.publish(geoFix(accuracyMetres = 12.4f))

        assertEquals(12.4f, snapshot("incident-1")?.location?.accuracyMetres)
    }

    @Test
    fun `no fix at all is a snapshot with no location, not a missing snapshot`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))

        assertNull(snapshot("incident-1")?.location)
    }

    @Test
    fun `the vitals are whatever the read has produced, and it is never awaited`() {
        vitalsRepository.snapshot = VitalsSnapshot(heartRateBpmAfter = 126, available = true)
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        vitals.start(WALL_CLOCK_MILLIS)

        assertFalse(snapshot("incident-1")!!.vitals.available)

        alertScope.runCurrent()
        assertEquals(126, snapshot("incident-1")?.vitals?.heartRateBpmAfter)
    }

    @Test
    fun `the battery is reported as the platform gave it, sentinel and all`() {
        val unknown = GuardianIncidentSnapshots(
            locator = locator,
            vitals = vitals,
            battery = FixedBatteryLevelReader(capacityPercent = BatteryLevelReader.UNKNOWN),
            deviceProfile = FixedDeviceProfile(),
            timeSource = clock,
            wallClock = { wallMillis },
        )
        unknown.onFallConfirmed("incident-1", verdict(isFall = true))

        assertEquals(
            BatteryLevelReader.UNKNOWN,
            runBlocking { unknown.snapshotFor("incident-1") }?.batteryPercent,
        )
    }

    @Test
    fun `the trace path is null until the countdown resolves and a dump is written`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))

        assertNull("the header has no outcome to carry until then", snapshot("incident-1")?.tracePath)
    }

    @Test
    fun `an attached trace is carried by every row written after it`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))

        subject.attachTrace("incident-1", "/traces/1-incident_1.imut")

        assertEquals("/traces/1-incident_1.imut", snapshot("incident-1")?.tracePath)
    }

    @Test
    fun `a failed dump clears the link rather than leaving a stale one`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        subject.attachTrace("incident-1", "/traces/1-incident_1.imut")

        subject.attachTrace("incident-1", null)

        assertNull(
            "a row must not point at a file that is no longer this incident's",
            snapshot("incident-1")?.tracePath,
        )
    }

    @Test
    fun `a trace attached for another incident is ignored, not applied to the live one`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        subject.onFallConfirmed("incident-2", verdict(isFall = true, decidedAtNanos = 9_000L))

        subject.attachTrace("incident-1", "/traces/1-incident_1.imut")

        assertNull(snapshot("incident-2")?.tracePath)
    }

    @Test
    fun `a trace attached when nothing is live is dropped without throwing`() {
        subject.attachTrace("incident-1", "/traces/1-incident_1.imut")

        assertNull(snapshot("incident-1"))
    }

    @Test
    fun `a refused fall's payload is what was true, and the rest is null rather than borrowed`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))
        locator.start("incident-1") { }
        locationProvider.publish(geoFix(accuracyMetres = 12.4f))
        vitals.start(WALL_CLOCK_MILLIS)
        alertScope.runCurrent()

        clock.advanceBySeconds(5.0)
        val fall = verdict(isFall = true, impactAtNanos = clock.nowNanos() - 2_000_000_000L, decidedAtNanos = 3_000L)

        val refused = subject.refusedSnapshot("incident-2", fall)

        assertEquals("incident-2", refused.incidentId)
        assertEquals(fall, refused.verdict)
        assertEquals(61, refused.batteryPercent)
        assertEquals("test-device", refused.deviceProfileId)
        assertNull(refused.location)
        assertFalse(refused.vitals.available)
        assertNull(refused.vitals.heartRateBpmAfter)
        assertEquals(WALL_CLOCK_MILLIS - 2_000L, refused.impactEpochMillis)
    }

    @Test
    fun `assembling a refused fall's payload does not make it the live incident`() {
        subject.onFallConfirmed("incident-1", verdict(isFall = true))

        subject.refusedSnapshot("incident-2", verdict(isFall = true, decidedAtNanos = 3_000L))

        assertEquals("incident-1", snapshot("incident-1")?.incidentId)
        assertNull("and the refused fall is not resolvable by id either", snapshot("incident-2"))
    }

    private companion object {
        const val WALL_CLOCK_MILLIS = 1_753_705_920_000L

        const val NO_IMPACT = -1L
    }
}
