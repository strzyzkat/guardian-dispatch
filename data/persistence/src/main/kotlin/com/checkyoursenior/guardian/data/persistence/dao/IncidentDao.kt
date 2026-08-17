package com.checkyoursenior.guardian.data.persistence.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity

@Dao
interface IncidentDao {
    @Upsert
    suspend fun upsert(incident: IncidentEntity)

    @Query("SELECT * FROM incidents WHERE incident_id = :incidentId")
    suspend fun byId(incidentId: String): IncidentEntity?

    @Query("SELECT * FROM incidents ORDER BY detected_at_epoch_millis DESC LIMIT :limit")
    suspend fun newest(limit: Int): List<IncidentEntity>

    @Query("UPDATE incidents SET trace_path = :tracePath WHERE incident_id = :incidentId")
    suspend fun attachTrace(incidentId: String, tracePath: String?): Int

    @Query(
        "SELECT * FROM incidents WHERE outcome = :outcome " +
            "ORDER BY detected_at_epoch_millis DESC LIMIT :limit",
    )
    suspend fun newestWithOutcome(outcome: String, limit: Int): List<IncidentEntity>

    @Query("DELETE FROM incidents WHERE detected_at_epoch_millis < :beforeEpochMillis")
    suspend fun deleteOlderThan(beforeEpochMillis: Long): Int

    @Query("DELETE FROM incidents")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM incidents")
    suspend fun count(): Int
}
