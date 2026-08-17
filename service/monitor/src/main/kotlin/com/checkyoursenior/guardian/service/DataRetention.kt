package com.checkyoursenior.guardian.service

import android.util.Log
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore

data class RetentionSweep(val rows: Int?, val traces: Int?) {
    companion object {
        val NOTHING = RetentionSweep(rows = null, traces = null)
    }
}

interface DataRetention {
    suspend fun sweep(): RetentionSweep

    object None : DataRetention {
        override suspend fun sweep() = RetentionSweep.NOTHING
    }
}

class GuardianDataRetention(
    private val repository: IncidentRepository,
    private val traces: TraceFileStore,
    private val wallClock: WallClock,
) : DataRetention, DiagnosedComponent {
    @Volatile
    var lastFailure: String? = null
        private set

    override val diagnosticName: String = "deleting old data"

    override val diagnosticFailure: String? get() = lastFailure

    override suspend fun sweep(): RetentionSweep {
        val nowEpochMillis = wallClock.nowMillis()
        val swept = RetentionSweep(
            rows = repository.sweepRetention(nowEpochMillis),
            traces = traces.prune(),
        )
        if (swept.rows == null || swept.traces == null) {
            lastFailure = "could not sweep " + listOfNotNull(
                "the stored incidents".takeIf { swept.rows == null },
                "the movement traces".takeIf { swept.traces == null },
            ).joinToString(" or ")
            Log.w(
                TAG,
                "retention is not being kept — rows=${swept.rows ?: "unreadable"}, " +
                    "traces=${swept.traces ?: "unreadable"}",
            )
        } else {
            lastFailure = null
            Log.i(TAG, "retention removed ${swept.rows} row(s) and ${swept.traces} trace(s)")
        }
        return swept
    }

    private companion object {
        const val TAG = "GuardianRetention"
    }
}

interface DataRetentionOwner {
    val dataRetention: DataRetention
}
