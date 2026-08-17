package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.countdown.Refusal
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IncidentHistoryWiringTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val alertScope = TestScope(StandardTestDispatcher())
    private val wallClock = MutableWallClock(1_760_000_000_000L)

    private val locator = IncidentLocator(ScriptedLocationProvider(), scheduler)
    private val vitals = IncidentVitals(ScriptedVitalsRepository(), alertScope)

    private val snapshots = GuardianIncidentSnapshots(
        locator = locator,
        vitals = vitals,
        battery = FixedBatteryLevelReader(),
        deviceProfile = FixedDeviceProfile(),
        timeSource = clock,
        wallClock = wallClock,
    )

    private val history = RecordingIncidentHistory()

    private val refusals = RefusedFallLog()

    private val collectors = IncidentCollectors(
        snapshots = snapshots,
        vitals = vitals,
        locator = locator,
        dispatch = DispatchCountdownListener(
            dispatcher = RecordingIncidentDispatcher(),
            contacts = { emptyList() },
            snapshots = snapshots,
            scope = alertScope,
        ),
        wakeLocks = WakeLockPolicy(RecordingWakeLockGate(clock), clock),
        engine = IncidentResolver.None,
        refusals = refusals,
        unresolved = RecordingUnresolvedIncidentStore(),
        wallClock = wallClock,
        history = history,
    )

    private fun startCountdown(): String {
        val verdict = verdict(isFall = true)
        collectors.arm(INCIDENT_ID, verdict)
        collectors.onStarted(INCIDENT_ID, remainingNanos = THIRTY_SECONDS_NANOS)
        return INCIDENT_ID
    }

    @Test
    fun `a rejected candidate reaches the history and is not an incident`() {
        val rejected = verdict(isFall = false)
        val effects = CountdownIncidentEffects(
            countdown = CountdownSession(scheduler, clock, downstream = collectors),
            wakeLocks = WakeLockPolicy(RecordingWakeLockGate(clock), clock),
            collectors = collectors,
            history = history,
        )

        effects.onCandidateRejected(rejected)

        assertEquals(listOf(rejected), history.rejections)
        assertEquals(
            "a candidate the engine refused is not an incident — that is the whole promise",
            emptyList<Pair<String, IncidentOutcome>>(),
            history.outcomes,
        )
    }

    @Test
    fun `the row exists from the moment the countdown starts, not from the moment it ends`() {
        startCountdown()

        assertEquals(listOf(INCIDENT_ID to IncidentOutcome.COUNTING), history.outcomes)
    }

    @Test
    fun `the user tapping I'M OK is CANCELLED`() {
        startCountdown()

        collectors.onCancelled(INCIDENT_ID)

        assertEquals(
            listOf(INCIDENT_ID to IncidentOutcome.COUNTING, INCIDENT_ID to IncidentOutcome.CANCELLED),
            history.outcomes,
        )
    }

    @Test
    fun `an expired countdown is DISPATCHED at expiry, not when the sends come back`() {
        startCountdown()

        collectors.onExpired(INCIDENT_ID)

        assertEquals(
            listOf(INCIDENT_ID to IncidentOutcome.COUNTING, INCIDENT_ID to IncidentOutcome.DISPATCHED),
            history.outcomes,
        )
    }

    @Test
    fun `a late false alarm is RETRACTED`() {
        startCountdown()
        collectors.onExpired(INCIDENT_ID)

        collectors.onRetracted(INCIDENT_ID)

        assertEquals(IncidentOutcome.RETRACTED, history.outcomes.last().second)
        assertEquals(3, history.outcomes.size)
    }

    @Test
    fun `the window closing writes nothing, because it is not a fact about the incident`() {
        startCountdown()
        collectors.onExpired(INCIDENT_ID)
        val afterDispatch = history.outcomes.toList()

        collectors.onClosed(INCIDENT_ID)

        assertEquals(afterDispatch, history.outcomes)
    }

    @Test
    fun `a refused second fall gets its own row, from the payload the caller holds`() {
        startCountdown()
        val refusedVerdict = verdict(isFall = true)
        collectors.arm(REFUSED_ID, refusedVerdict)

        collectors.onRefused(Refusal(REFUSED_ID, INCIDENT_ID, RefusalReason.INCIDENT_OPEN))

        val row = history.refusals.single()
        assertEquals(REFUSED_ID, row.incidentId)
        assertEquals(
            "the verdict is the row's whole subject — the engine said a person fell",
            refusedVerdict,
            row.verdict,
        )
        assertNull("nothing searched for a fix, because no countdown ran", row.location)
        assertFalse("nothing read a pulse either", row.vitals.available)
        assertNotNull("and an unavailable vitals snapshot owes a reason", row.vitals.unavailableReason)
        assertEquals(listOf(INCIDENT_ID to IncidentOutcome.COUNTING), history.outcomes)
    }

    @Test
    fun `a refusal whose fall was never armed is logged and not written as a row of nulls`() {
        startCountdown()

        collectors.onRefused(Refusal("incident-unarmed", INCIDENT_ID, RefusalReason.COUNTDOWN_LIVE))

        assertEquals(emptyList<Any>(), history.refusals)
        assertEquals(1, refusals.refusals.size)
        assertNull(refusals.refusals.last().verdict)
    }

    private companion object {
        const val INCIDENT_ID = "incident-2000"
        const val REFUSED_ID = "incident-2001"
        const val THIRTY_SECONDS_NANOS = 30_000_000_000L
    }
}
