package com.checkyoursenior.guardian.service

import android.util.Log
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.toGeoFix
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.model.incident.FallFact
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.fallStory

interface IncidentJournal {
    suspend fun newest(limit: Int): IncidentHistoryPage

    suspend fun detail(incidentId: String): IncidentDetail?

    object None : IncidentJournal {
        override suspend fun newest(limit: Int): IncidentHistoryPage = IncidentHistoryPage.Unavailable

        override suspend fun detail(incidentId: String): IncidentDetail? = null
    }
}

data class IncidentHistoryPage(
    val incidents: List<IncidentSummary>,
    val unavailable: Boolean = false,
    val unreadableRows: Int = 0,
) {
    companion object {
        val Unavailable = IncidentHistoryPage(incidents = emptyList(), unavailable = true)
    }
}

data class IncidentSummary(
    val incidentId: String,
    val outcome: IncidentOutcome,
    val detectedAtEpochMillis: Long,
    val hadLocation: Boolean,
)

data class IncidentDetail(
    val summary: IncidentSummary,
    val impactEpochMillis: Long,
    val batteryPercent: Int,
    val story: List<FallFact>,
    val location: GeoFix?,
    val attempts: List<DispatchAttemptSummary>,
    val tracePath: String?,
    val attemptsUnavailable: Boolean = false,
)

data class DispatchAttemptSummary(
    val contactName: String,
    val succeeded: Boolean,
    val reason: DispatchReason,
    val attemptNumber: Int,
    val attemptedAtEpochMillis: Long,
)

class RoomIncidentJournal(private val repository: IncidentRepository) : IncidentJournal {
    override suspend fun newest(limit: Int): IncidentHistoryPage {
        val rows = repository.newest(limit) ?: return IncidentHistoryPage.Unavailable
        val summaries = rows.mapNotNull { it.toSummary() }
        return IncidentHistoryPage(
            incidents = summaries,
            unreadableRows = rows.size - summaries.size,
        )
    }

    override suspend fun detail(incidentId: String): IncidentDetail? {
        val row = repository.rowFor(incidentId) ?: return null
        val attempts = repository.attemptsFor(incidentId)
        return IncidentDetail(
            attemptsUnavailable = attempts == null,
            summary = row.toSummary() ?: return null,
            impactEpochMillis = row.impactEpochMillis,
            batteryPercent = row.batteryPercent,
            story = row.verdict.features.fallStory(),
            location = row.fixOrNull(),
            attempts = attempts.orEmpty().map { attempt ->
                DispatchAttemptSummary(
                    contactName = attempt.target.displayName,
                    succeeded = attempt.success,
                    reason = DispatchReason.entries.firstOrNull { it.name == attempt.reason }
                        ?: DispatchReason.UNKNOWN,
                    attemptNumber = attempt.attemptNumber,
                    attemptedAtEpochMillis = attempt.attemptedAtEpochMillis,
                )
            },
            tracePath = row.tracePath,
        )
    }

    private fun IncidentEntity.toSummary(): IncidentSummary? {
        val known = IncidentOutcome.entries.firstOrNull { it.name == outcome }
        if (known == null) {
            Log.w(TAG, "dropping incident $incidentId: this build does not know outcome '$outcome'")
            return null
        }
        return IncidentSummary(
            incidentId = incidentId,
            outcome = known,
            detectedAtEpochMillis = detectedAtEpochMillis,
            hadLocation = fixOrNull() != null,
        )
    }

    private fun IncidentEntity.fixOrNull(): GeoFix? = try {
        location?.toGeoFix()
    } catch (e: IllegalStateException) {
        Log.w(TAG, "incident $incidentId holds a partially recorded location", e)
        null
    }

    private companion object {
        const val TAG = "GuardianJournal"
    }
}
