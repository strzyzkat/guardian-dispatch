package com.checkyoursenior.guardian.service

import android.util.Log
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.DispatchAttempt
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.emergency.dispatch.IncidentSnapshotSource
import com.checkyoursenior.guardian.emergency.dispatch.RecordedDispatch
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface IncidentHistory {
    fun record(incidentId: String, outcome: IncidentOutcome)

    fun recordRejection(verdict: FallVerdict)

    fun recordSuppressedDrop(verdict: FallVerdict, rejectedAtEpochMillis: Long, tracePath: String?)

    fun attachTrace(incidentId: String, tracePath: String?)

    fun recordRefusal(snapshot: IncidentSnapshot, liveIncidentId: String, refusalReason: String)

    fun recordDispatch(
        incidentId: String,
        alertKind: String,
        attemptNumber: Int,
        results: List<RecordedDispatch>,
    )

    object None : IncidentHistory {
        override fun record(incidentId: String, outcome: IncidentOutcome) = Unit

        override fun recordRejection(verdict: FallVerdict) = Unit

        override fun recordSuppressedDrop(
            verdict: FallVerdict,
            rejectedAtEpochMillis: Long,
            tracePath: String?,
        ) = Unit

        override fun attachTrace(incidentId: String, tracePath: String?) = Unit

        override fun recordRefusal(
            snapshot: IncidentSnapshot,
            liveIncidentId: String,
            refusalReason: String,
        ) = Unit

        override fun recordDispatch(
            incidentId: String,
            alertKind: String,
            attemptNumber: Int,
            results: List<RecordedDispatch>,
        ) = Unit
    }
}

class RepositoryIncidentHistory(
    private val repository: IncidentRepository,
    private val snapshots: IncidentSnapshotSource,
    private val wallClock: WallClock,
    private val scope: CoroutineScope,
) : IncidentHistory {
    private val writes = Mutex()

    private fun order(write: suspend () -> Unit) {
        scope.launch { writes.withLock { write() } }
    }

    override fun record(incidentId: String, outcome: IncidentOutcome) = order {
        val snapshot = snapshots.snapshotFor(incidentId)
        if (snapshot == null) {
            Log.w(TAG, "$outcome for $incidentId, which nothing is known about; not stored")
            return@order
        }
        repository.record(snapshot, outcome, wallClock.nowMillis())
    }

    override fun recordRejection(verdict: FallVerdict) {
        val rejectedAt = wallClock.nowMillis()
        order { repository.recordRejection(verdict, rejectedAt) }
    }

    override fun recordSuppressedDrop(verdict: FallVerdict, rejectedAtEpochMillis: Long, tracePath: String?) =
        order { repository.recordRejection(verdict, rejectedAtEpochMillis, tracePath) }

    override fun attachTrace(incidentId: String, tracePath: String?) =
        order { repository.attachTrace(incidentId, tracePath) }

    override fun recordDispatch(
        incidentId: String,
        alertKind: String,
        attemptNumber: Int,
        results: List<RecordedDispatch>,
    ) {
        val round = results.map { DispatchAttempt(it.result, it.reason.name) }
        order { repository.recordDispatch(incidentId, alertKind, attemptNumber, round) }
    }

    override fun recordRefusal(snapshot: IncidentSnapshot, liveIncidentId: String, refusalReason: String) {
        val refusedAt = wallClock.nowMillis()
        order { repository.recordRefusal(snapshot, refusedAt, liveIncidentId, refusalReason) }
    }

    private companion object {
        const val TAG = "GuardianHistory"
    }
}
