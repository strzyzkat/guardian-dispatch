package com.checkyoursenior.guardian.data.persistence

import android.database.SQLException
import android.util.Log
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.DispatchResultEntity
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.toEntity
import com.checkyoursenior.guardian.data.persistence.entity.toRejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.toSnapshot
import com.checkyoursenior.guardian.model.incident.IncidentOutcome

@Suppress("TooManyFunctions")
interface IncidentRepository {
    suspend fun record(
        snapshot: IncidentSnapshot,
        outcome: IncidentOutcome,
        detectedAtEpochMillis: Long,
    ): Boolean

    suspend fun recordRefusal(
        snapshot: IncidentSnapshot,
        refusedAtEpochMillis: Long,
        liveIncidentId: String,
        refusalReason: String,
    ): Boolean

    suspend fun recordDispatch(
        incidentId: String,
        alertKind: String,
        attemptNumber: Int,
        results: List<DispatchAttempt>,
    ): Boolean

    suspend fun recordRejection(
        verdict: FallVerdict,
        rejectedAtEpochMillis: Long,
        tracePath: String? = null,
    ): Boolean

    suspend fun attachTrace(incidentId: String, tracePath: String?): Boolean

    suspend fun snapshotFor(incidentId: String): IncidentSnapshot?

    suspend fun newest(limit: Int): List<IncidentEntity>?

    suspend fun newestWithOutcome(outcome: String, limit: Int): List<IncidentEntity>?

    suspend fun rowFor(incidentId: String): IncidentEntity?

    suspend fun attemptsFor(incidentId: String): List<DispatchResultEntity>?

    suspend fun sweepRetention(nowEpochMillis: Long): Int?

    @Suppress("TooManyFunctions")
    object None : IncidentRepository {
        override suspend fun record(
            snapshot: IncidentSnapshot,
            outcome: IncidentOutcome,
            detectedAtEpochMillis: Long,
        ) = false

        override suspend fun recordRefusal(
            snapshot: IncidentSnapshot,
            refusedAtEpochMillis: Long,
            liveIncidentId: String,
            refusalReason: String,
        ) = false

        override suspend fun recordDispatch(
            incidentId: String,
            alertKind: String,
            attemptNumber: Int,
            results: List<DispatchAttempt>,
        ) = false

        override suspend fun recordRejection(
            verdict: FallVerdict,
            rejectedAtEpochMillis: Long,
            tracePath: String?,
        ) = false

        override suspend fun attachTrace(incidentId: String, tracePath: String?) = false

        override suspend fun snapshotFor(incidentId: String): IncidentSnapshot? = null

        override suspend fun rowFor(incidentId: String): IncidentEntity? = null

        override suspend fun attemptsFor(incidentId: String): List<DispatchResultEntity>? = null

        override suspend fun newest(limit: Int): List<IncidentEntity>? = null

        override suspend fun newestWithOutcome(outcome: String, limit: Int): List<IncidentEntity>? = null

        override suspend fun sweepRetention(nowEpochMillis: Long): Int? = null
    }
}

class RoomIncidentRepository(
    private val database: GuardianDatabase,
    private val retainedRejections: Int = RejectedCandidateEntity.RETAINED_ROWS,
    private val retentionMillis: Long = RETENTION_MILLIS,
) : IncidentRepository {
    override suspend fun record(
        snapshot: IncidentSnapshot,
        outcome: IncidentOutcome,
        detectedAtEpochMillis: Long,
    ): Boolean = wrote("record ${outcome.name} for ${snapshot.incidentId}") {
        database.incidents().upsert(snapshot.toEntity(outcome, detectedAtEpochMillis))
    }

    override suspend fun recordRefusal(
        snapshot: IncidentSnapshot,
        refusedAtEpochMillis: Long,
        liveIncidentId: String,
        refusalReason: String,
    ): Boolean = wrote("record a fall refused for $liveIncidentId") {
        database.incidents().upsert(
            snapshot.toEntity(IncidentOutcome.REFUSED, refusedAtEpochMillis, liveIncidentId, refusalReason),
        )
    }

    override suspend fun recordDispatch(
        incidentId: String,
        alertKind: String,
        attemptNumber: Int,
        results: List<DispatchAttempt>,
    ): Boolean = wrote("record ${results.size} dispatch result(s) for $incidentId") {
        database.dispatchResults().insertAll(
            results.map { it.result.toEntity(incidentId, alertKind, attemptNumber, it.reason) },
        )
    }

    override suspend fun recordRejection(
        verdict: FallVerdict,
        rejectedAtEpochMillis: Long,
        tracePath: String?,
    ): Boolean = wrote("record a rejected candidate") {
        val dao = database.rejectedCandidates()
        dao.insert(verdict.toRejectedCandidateEntity(rejectedAtEpochMillis, tracePath))
        dao.trimToNewest(retainedRejections)
    }

    override suspend fun attachTrace(incidentId: String, tracePath: String?): Boolean =
        read("attach $tracePath to $incidentId") {
            database.incidents().attachTrace(incidentId, tracePath)
        }?.let { it > 0 } == true

    override suspend fun snapshotFor(incidentId: String): IncidentSnapshot? =
        read("read the snapshot for $incidentId") {
            database.incidents().byId(incidentId)?.toSnapshot()
        }

    override suspend fun rowFor(incidentId: String): IncidentEntity? =
        read("read the row for $incidentId") { database.incidents().byId(incidentId) }

    override suspend fun newest(limit: Int): List<IncidentEntity>? =
        read("read the newest $limit incident(s)") { database.incidents().newest(limit) }

    override suspend fun newestWithOutcome(outcome: String, limit: Int): List<IncidentEntity>? =
        read("read the newest $limit $outcome incident(s)") {
            database.incidents().newestWithOutcome(outcome, limit)
        }

    override suspend fun attemptsFor(incidentId: String): List<DispatchResultEntity>? =
        read("read the attempts for $incidentId") { database.dispatchResults().forIncident(incidentId) }

    override suspend fun sweepRetention(nowEpochMillis: Long): Int? {
        val before = nowEpochMillis - retentionMillis
        val incidents = read("sweep incidents older than ${retentionMillis}ms") {
            database.incidents().deleteOlderThan(before)
        }
        val rejections = read("sweep rejected candidates older than ${retentionMillis}ms") {
            database.rejectedCandidates().deleteOlderThan(before)
        }
        if (incidents == null || rejections == null) return null
        return incidents + rejections
    }

    private inline fun <T> read(what: String, block: () -> T): T? = try {
        block()
    } catch (e: SQLException) {
        failed(what, e)
    } catch (e: IllegalStateException) {
        failed(what, e)
    } catch (e: IllegalArgumentException) {
        failed(what, e)
    }

    private inline fun wrote(what: String, block: () -> Unit): Boolean = read(what) { block() } != null

    private fun <T> failed(what: String, e: Exception): T? {
        Log.w(TAG, "could not $what; the history is incomplete, the alert path is not", e)
        return null
    }

    companion object {
        private const val TAG = "GuardianHistory"

        const val RETENTION_MILLIS: Long = 365L * 24 * 60 * 60 * 1000
    }
}
