package com.checkyoursenior.guardian.data.persistence

import android.database.SQLException
import android.util.Log
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity

interface RejectionRepository {
    suspend fun newest(limit: Int): List<RejectedCandidateEntity>?

    object None : RejectionRepository {
        override suspend fun newest(limit: Int): List<RejectedCandidateEntity>? = null
    }
}

class RoomRejectionRepository(private val database: GuardianDatabase) : RejectionRepository {
    override suspend fun newest(limit: Int): List<RejectedCandidateEntity>? = try {
        database.rejectedCandidates().newest(limit)
    } catch (e: SQLException) {
        failed(e)
    } catch (e: IllegalStateException) {
        failed(e)
    } catch (e: IllegalArgumentException) {
        failed(e)
    }

    private fun failed(e: Exception): List<RejectedCandidateEntity>? {
        Log.w(TAG, "could not read the rejected candidates; the diagnostics list is missing", e)
        return null
    }

    private companion object {
        const val TAG = "GuardianRejections"
    }
}
