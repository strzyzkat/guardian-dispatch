package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.UnresolvedIncident
import com.checkyoursenior.guardian.model.incident.toRecord
import com.checkyoursenior.guardian.model.incident.toVerdict
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer

class IncidentCollectors(
    private val snapshots: GuardianIncidentSnapshots,
    private val vitals: IncidentVitals,
    private val locator: IncidentLocator,
    private val dispatch: DispatchCountdownListener,
    private val wakeLocks: WakeLockPolicy,
    private val engine: IncidentResolver = IncidentResolver.None,
    private val refusals: RefusedFallLog,
    private val unresolved: UnresolvedIncidentStore,
    private val wallClock: WallClock,
    private val history: IncidentHistory = IncidentHistory.None,
    private val traces: IncidentTraces = IncidentTraces.None,
    private val windowAlarm: WindowAlarm = WindowAlarm.None,
    private val countdown: CountdownConfig = CountdownConfig(),
) : CountdownListener, DiagnosedComponent {
    @Volatile
    private var pending: Armed? = null

    @Volatile
    var lastRecordFailure: String? = null
        private set

    override val diagnosticName: String = "saving what happened"

    override val diagnosticFailure: String?
        get() = lastRecordFailure

    private data class Armed(
        val incidentId: String,
        val verdict: FallVerdict,
        val resumed: UnresolvedIncident?,
    )

    fun arm(incidentId: String, verdict: FallVerdict) {
        pending = Armed(incidentId, verdict, resumed = null)
    }

    fun armResumed(incident: UnresolvedIncident) {
        pending = Armed(incident.incidentId, incident.verdict.toVerdict(), resumed = incident)
    }

    override fun onStarted(incidentId: String, remainingNanos: Long) {
        val armed = pending?.takeIf { it.incidentId == incidentId } ?: return
        wakeLocks.hold(
            WakeReason.COUNTDOWN,
            remainingNanos + CountdownIncidentEffects.COUNTDOWN_WAKE_MARGIN_NANOS,
        )
        val resumed = armed.resumed
        val impactEpochMillis = if (resumed == null) {
            snapshots.onFallConfirmed(armed.incidentId, armed.verdict)
        } else {
            snapshots.onIncidentResumed(armed.incidentId, armed.verdict, resumed.impactEpochMillis)
            resumed.impactEpochMillis
        }
        val record = resumed ?: UnresolvedIncident(
            incidentId = armed.incidentId,
            startedAtEpochMillis = wallClock.nowMillis(),
            impactEpochMillis = impactEpochMillis,
            verdict = armed.verdict.toRecord(),
        )
        if (!unresolved.save(record)) {
            lastRecordFailure = "${armed.incidentId} was not written down; a reboot will lose it"
        }
        vitals.start(impactEpochMillis)
        locator.start(armed.incidentId) { update ->
            if (update.isFollowUp) dispatch.onLocationImproved(armed.incidentId)
        }
        history.record(armed.incidentId, IncidentOutcome.COUNTING)
    }

    override fun onTick(incidentId: String, remainingNanos: Long) = Unit

    override fun onRefused(refusal: Refusal) {
        val armed = pending?.takeIf { it.incidentId == refusal.incidentId }
        refusals.record(RefusedFall(refusal, armed?.verdict))
        if (armed != null) {
            history.recordRefusal(
                snapshot = snapshots.refusedSnapshot(refusal.incidentId, armed.verdict),
                liveIncidentId = refusal.liveIncidentId,
                refusalReason = refusal.reason.name,
            )
        }
        traces.onOutcome(refusal.incidentId, IncidentOutcome.REFUSED, FalseAlarmAnswer.NOT_ASKED)
        engine.onIncidentResolved()
    }

    override fun onCancelled(incidentId: String) {
        history.record(incidentId, IncidentOutcome.CANCELLED)
        traces.onOutcome(incidentId, IncidentOutcome.CANCELLED, FalseAlarmAnswer.NOT_ASKED)
        settle()
    }

    fun onFalseAlarmAnswer(incidentId: String, answer: FalseAlarmAnswer) {
        traces.onFalseAlarmAnswer(incidentId, answer)
    }

    override fun onExpired(incidentId: String) {
        if (!unresolved.clear()) {
            lastRecordFailure = "$incidentId is dispatched but still on disk; a reboot may alert twice"
        }
        locator.beginRefinementWindow(incidentId)
        history.record(incidentId, IncidentOutcome.DISPATCHED)
        traces.onOutcome(incidentId, IncidentOutcome.DISPATCHED, FalseAlarmAnswer.NOT_ASKED)
        engine.onIncidentResolved()
        windowAlarm.armWindowClose(
            countdown.openWindowNanos + CountdownIncidentEffects.COUNTDOWN_WAKE_MARGIN_NANOS,
        )
    }

    override fun onRetracted(incidentId: String) {
        history.record(incidentId, IncidentOutcome.RETRACTED)
        traces.onOutcome(incidentId, IncidentOutcome.RETRACTED, FalseAlarmAnswer.NOT_ASKED)
        settle()
    }

    override fun onClosed(incidentId: String) {
        traces.onClosed(incidentId)
        settle()
    }

    private fun settle() {
        locator.stop()
        wakeLocks.release(WakeReason.COUNTDOWN)
        unresolved.clear()
        engine.onIncidentResolved()
        windowAlarm.cancelWindowClose()
    }
}

fun interface IncidentResolver {
    fun onIncidentResolved()

    companion object {
        val None: IncidentResolver = IncidentResolver {}
    }
}
