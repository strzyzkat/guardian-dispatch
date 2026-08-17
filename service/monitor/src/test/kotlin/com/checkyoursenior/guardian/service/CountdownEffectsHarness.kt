package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.emergency.countdown.CompositeCountdownListener
import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

@OptIn(ExperimentalCoroutinesApi::class)
internal class CountdownEffectsHarness {
    val clock = VirtualClock()
    val scheduler = VirtualScheduler(clock)
    val gate = RecordingWakeLockGate(clock)
    val policy = WakeLockPolicy(gate, clock)
    val config = CountdownConfig()

    val locationProvider = ScriptedLocationProvider()
    val locator = IncidentLocator(locationProvider, scheduler)
    val vitalsRepository = ScriptedVitalsRepository()
    val alertScope = TestScope(StandardTestDispatcher())
    val vitals = IncidentVitals(vitalsRepository, alertScope)
    val dispatcher = RecordingIncidentDispatcher()

    val wallClock = MutableWallClock(WALL_CLOCK_MILLIS)

    val snapshots = GuardianIncidentSnapshots(
        locator = locator,
        vitals = vitals,
        battery = FixedBatteryLevelReader(),
        deviceProfile = FixedDeviceProfile(),
        timeSource = clock,
        wallClock = wallClock,
    )

    val dispatch = DispatchCountdownListener(
        dispatcher = dispatcher,
        contacts = { listOf(contact()) },
        snapshots = snapshots,
        scope = alertScope,
        onLocationSent = { incidentId, fix -> locator.onLocationSent(incidentId, fix?.accuracyMetres) },
    )

    val resolved = mutableListOf<Long>()
    val refusals = RefusedFallLog()
    val unresolved = RecordingUnresolvedIncidentStore()
    val history = RecordingIncidentHistory()
    val traces = RecordingIncidentTraces()

    val captureRequests = mutableListOf<Long>()
    val traceSource = IncidentTraceSource { centreNanos ->
        captureRequests += centreNanos
        CAPTURE
    }

    val windowAlarm = RecordingWindowAlarm()

    val collectors = IncidentCollectors(
        snapshots = snapshots,
        vitals = vitals,
        locator = locator,
        dispatch = dispatch,
        wakeLocks = policy,
        engine = { resolved += clock.nowNanos() },
        refusals = refusals,
        unresolved = unresolved,
        wallClock = wallClock,
        history = history,
        traces = traces,
        windowAlarm = windowAlarm,
    )

    val watch = CountdownWatch()

    val session = CountdownSession(
        scheduler,
        clock,
        downstream = CompositeCountdownListener.of(collectors, dispatch, watch),
        configSource = { config },
    )

    val effects = CountdownIncidentEffects(session, policy, collectors, history, traceSource, traces)

    fun settle() {
        clock.runDueTasks()
        alertScope.runCurrent()
    }

    fun settleAt(atNanos: Long) {
        clock.advanceTo(atNanos)
        settle()
    }

    companion object {
        const val WALL_CLOCK_MILLIS = 1_753_705_920_000L

        const val RESUMED_INCIDENT = "incident-from-before-the-reboot"

        val CAPTURE = TraceCapture.EMPTY.copy(achievedRateHz = 203f)
    }
}
