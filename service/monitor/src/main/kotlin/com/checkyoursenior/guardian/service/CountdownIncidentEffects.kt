package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession

class CountdownIncidentEffects(
    private val countdown: CountdownSession,
    private val wakeLocks: WakeLockPolicy,
    private val collectors: IncidentCollectors,
    private val history: IncidentHistory = IncidentHistory.None,
    private val traceSource: IncidentTraceSource = IncidentTraceSource.None,
    private val traces: IncidentTraces = IncidentTraces.None,
) : IncidentEffects {
    override fun onFallConfirmed(verdict: FallVerdict) {
        wakeLocks.holdAtLeast(WakeReason.COUNTDOWN, HOP_WAKE_NANOS)

        val incidentId = incidentIdFor(verdict)
        collectors.arm(incidentId, verdict)
        traces.onFallConfirmed(incidentId, verdict, traceSource.capture(ImutHeaders.centreOf(verdict)))
        countdown.start(incidentId)
    }

    override fun onCandidateRejected(verdict: FallVerdict) {
        if (verdict.suppressionReason != SuppressionReason.CLASSIFIED_AS_DEVICE_DROP) {
            history.recordRejection(verdict)
            return
        }
        traces.onSuppressedDrop(
            incidentId = incidentIdFor(verdict),
            verdict = verdict,
            capture = traceSource.capture(ImutHeaders.centreOf(verdict)),
        )
    }

    override fun onServiceGap(gap: ServiceGap) = Unit

    private fun incidentIdFor(verdict: FallVerdict): String = "incident-${verdict.decidedAtNanos}"

    @Suppress("MagicNumber")
    companion object {
        const val COUNTDOWN_WAKE_MARGIN_NANOS: Long = 1_000_000_000L

        const val HOP_WAKE_NANOS: Long = 1_000_000_000L
    }
}
