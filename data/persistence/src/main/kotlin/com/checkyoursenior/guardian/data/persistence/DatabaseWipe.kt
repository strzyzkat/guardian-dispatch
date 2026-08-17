package com.checkyoursenior.guardian.data.persistence

import android.database.SQLException
import android.util.Log
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun interface DatabaseWipe {
    suspend fun wipe(): Boolean

    companion object {
        val None: DatabaseWipe = DatabaseWipe { false }
    }
}

class RoomDatabaseWipe(private val database: GuardianDatabase) : DatabaseWipe {
    override suspend fun wipe(): Boolean = try {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        true
    } catch (e: SQLException) {
        failed(e)
    } catch (e: IllegalStateException) {
        failed(e)
    }

    private fun failed(e: Exception): Boolean {
        Log.w(TAG, "the database was not wiped; the user has been promised it was", e)
        return false
    }

    private companion object {
        const val TAG = "GuardianWipe"
    }
}
