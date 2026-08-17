package com.checkyoursenior.guardian.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.checkyoursenior.guardian.data.persistence.entity.DispatchResultEntity

@Dao
interface DispatchResultDao {
    @Insert
    suspend fun insert(result: DispatchResultEntity): Long

    @Insert
    suspend fun insertAll(results: List<DispatchResultEntity>): List<Long>

    @Query(
        "SELECT * FROM dispatch_results WHERE incident_id = :incidentId " +
            "ORDER BY attempted_at_epoch_millis ASC, id ASC",
    )
    suspend fun forIncident(incidentId: String): List<DispatchResultEntity>

    @Query("SELECT COUNT(*) FROM dispatch_results")
    suspend fun count(): Int
}
