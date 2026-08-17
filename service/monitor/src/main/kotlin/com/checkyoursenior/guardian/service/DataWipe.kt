package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.data.persistence.DatabaseWipe
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession

fun interface PreferenceFiles {
    fun delete(name: String): Boolean

    companion object {
        val None: PreferenceFiles = PreferenceFiles { true }
    }
}

class AndroidPreferenceFiles(context: Context) : PreferenceFiles {
    private val context = context.applicationContext

    override fun delete(name: String): Boolean = context.deleteSharedPreferences(name)
}

data class WipeReport(
    val database: Boolean,
    val traces: Boolean,
    val preferences: Boolean,
) {
    val complete: Boolean get() = database && traces && preferences
}

class DataWipe(
    private val countdown: CountdownSession,
    private val controller: MonitorController,
    private val database: DatabaseWipe,
    private val traces: TraceFileStore,
    private val preferences: PreferenceFiles,
) {
    suspend fun wipe(): WipeReport {
        countdown.abandon()
        controller.stop()
        val database = database.wipe()
        val traces = traces.deleteAll()
        val preferences = WIPED_PREFERENCE_FILES.map { preferences.delete(it) }.all { it }
        return WipeReport(database = database, traces = traces, preferences = preferences)
    }

    companion object {
        val WIPED_PREFERENCE_FILES: List<String> = listOf("guardian-monitor", "guardian-incident")
    }
}
