package com.checkyoursenior.guardian.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity

@Dao
interface RejectedCandidateDao {
    @Insert
    suspend fun insert(candidate: RejectedCandidateEntity): Long

    @Query("SELECT * FROM rejected_candidates ORDER BY rejected_at_epoch_millis DESC, id DESC LIMIT :limit")
    suspend fun newest(limit: Int): List<RejectedCandidateEntity>

    @Transaction
    @Query(
        "DELETE FROM rejected_candidates WHERE id NOT IN (" +
            "SELECT id FROM rejected_candidates " +
            "ORDER BY rejected_at_epoch_millis DESC, id DESC LIMIT :keep" +
            ")",
    )
    suspend fun trimToNewest(keep: Int): Int

    @Query(
        "SELECT * FROM rejected_candidates WHERE suppression_reason = :reason " +
            "ORDER BY rejected_at_epoch_millis DESC, id DESC LIMIT :limit",
    )
    suspend fun newestWithReason(reason: String, limit: Int): List<RejectedCandidateEntity>

    @Query("DELETE FROM rejected_candidates WHERE rejected_at_epoch_millis < :beforeEpochMillis")
    suspend fun deleteOlderThan(beforeEpochMillis: Long): Int

    @Query("DELETE FROM rejected_candidates")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM rejected_candidates")
    suspend fun count(): Int
}
