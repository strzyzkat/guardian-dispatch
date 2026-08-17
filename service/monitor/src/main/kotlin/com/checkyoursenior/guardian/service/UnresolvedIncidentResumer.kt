package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.countdown.ResumeOutcome

class UnresolvedIncidentResumer(
    private val store: UnresolvedIncidentStore,
    private val collectors: IncidentCollectors,
    private val session: CountdownSession,
    private val wallClock: WallClock,
) : IncidentResumption {
    override fun resumeIfPending(): Boolean {
        val incident = store.load() ?: return false
        collectors.armResumed(incident)
        session.resume(incident.incidentId, elapsedNanosSince(incident.startedAtEpochMillis)) { outcome ->
            if (outcome == ResumeOutcome.REFUSED_TOO_OLD) store.clear()
        }
        return true
    }

    private fun elapsedNanosSince(startedAtEpochMillis: Long): Long =
        (wallClock.nowMillis() - startedAtEpochMillis).coerceAtLeast(0L) * NANOS_PER_MILLI

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

fun interface IncidentResumption {
    fun resumeIfPending(): Boolean
}

interface UnresolvedIncidentOwner {
    val unresolvedIncidents: IncidentResumption
}
