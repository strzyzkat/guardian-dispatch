package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

interface IncidentTraces {
    fun onFallConfirmed(incidentId: String, verdict: FallVerdict, capture: TraceCapture)

    fun onSuppressedDrop(incidentId: String, verdict: FallVerdict, capture: TraceCapture)

    fun onOutcome(incidentId: String, outcome: IncidentOutcome, answer: FalseAlarmAnswer)

    fun onFalseAlarmAnswer(incidentId: String, answer: FalseAlarmAnswer)

    fun onClosed(incidentId: String)

    object None : IncidentTraces {
        override fun onFallConfirmed(incidentId: String, verdict: FallVerdict, capture: TraceCapture) = Unit

        override fun onSuppressedDrop(incidentId: String, verdict: FallVerdict, capture: TraceCapture) = Unit

        override fun onOutcome(incidentId: String, outcome: IncidentOutcome, answer: FalseAlarmAnswer) = Unit

        override fun onFalseAlarmAnswer(incidentId: String, answer: FalseAlarmAnswer) = Unit

        override fun onClosed(incidentId: String) = Unit
    }

    companion object {
        const val MAX_HELD_CAPTURES: Int = 2
    }
}

class StoredIncidentTraces(
    private val store: TraceFileStore,
    private val history: IncidentHistory,
    private val snapshots: GuardianIncidentSnapshots,
    private val wallClock: WallClock,
    private val generator: String,
    private val scope: CoroutineScope,
) : IncidentTraces {
    private class Held(val incidentId: String, val verdict: FallVerdict, val capture: TraceCapture)

    private val held = mutableListOf<Held>()

    private var lastWritten: Pair<String, File>? = null

    override fun onFallConfirmed(incidentId: String, verdict: FallVerdict, capture: TraceCapture) {
        synchronized(held) {
            held.removeAll { it.incidentId == incidentId }
            held += Held(incidentId, verdict, capture)
            while (held.size > IncidentTraces.MAX_HELD_CAPTURES) held.removeAt(0)
        }
    }

    override fun onSuppressedDrop(incidentId: String, verdict: FallVerdict, capture: TraceCapture) {
        val rejectedAtEpochMillis = wallClock.nowMillis()
        scope.launch {
            val file = store.write(
                incidentId = incidentId,
                samples = capture.samples,
                header = ImutHeaders.forSuppressedDrop(incidentId, verdict, capture, generator),
            )
            history.recordSuppressedDrop(verdict, rejectedAtEpochMillis, file?.absolutePath)
        }
    }

    override fun onOutcome(incidentId: String, outcome: IncidentOutcome, answer: FalseAlarmAnswer) {
        val window = synchronized(held) { held.firstOrNull { it.incidentId == incidentId } } ?: return
        if (outcome.releasesTheWindow) release(incidentId)
        scope.launch {
            val superseded = lastWritten?.takeIf { it.first == incidentId }?.second
            val file = store.write(
                incidentId = incidentId,
                samples = window.capture.samples,
                header = ImutHeaders.forIncident(
                    incidentId, window.verdict, outcome, window.capture, generator, answer,
                ),
                supersedes = superseded,
            )
            if (file != null) lastWritten = incidentId to file
            snapshots.attachTrace(incidentId, file?.absolutePath)
            history.attachTrace(incidentId, file?.absolutePath)
        }
    }

    override fun onFalseAlarmAnswer(incidentId: String, answer: FalseAlarmAnswer) {
        if (answer == FalseAlarmAnswer.NOT_ASKED) return
        onOutcome(incidentId, IncidentOutcome.CANCELLED, answer)
        release(incidentId)
    }

    override fun onClosed(incidentId: String) = release(incidentId)

    private fun release(incidentId: String) {
        synchronized(held) { held.removeAll { it.incidentId == incidentId } }
    }

    private val IncidentOutcome.releasesTheWindow: Boolean
        get() = this != IncidentOutcome.DISPATCHED && this != IncidentOutcome.CANCELLED
}
