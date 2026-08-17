package com.checkyoursenior.guardian.service

import android.content.SharedPreferences
import android.util.Log
import com.checkyoursenior.guardian.data.persistence.security.SecurePreferences
import com.checkyoursenior.guardian.model.incident.UnresolvedIncident
import com.checkyoursenior.guardian.model.incident.UnresolvedIncidents
import java.io.IOException
import java.security.GeneralSecurityException

interface UnresolvedIncidentStore {
    fun load(): UnresolvedIncident?

    fun save(incident: UnresolvedIncident): Boolean

    fun clear(): Boolean
}

class SharedPreferencesUnresolvedIncidentStore(
    securePreferences: SecurePreferences,
) : UnresolvedIncidentStore {
    private val preferences: SharedPreferences? by lazy {
        try {
            securePreferences.open(FILE_NAME)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "the encrypted record cannot be opened; no countdown will resume", e)
            null
        } catch (e: IOException) {
            Log.w(TAG, "the encrypted record cannot be opened; no countdown will resume", e)
            null
        }
    }

    override fun load(): UnresolvedIncident? =
        preferences?.getString(KEY_UNRESOLVED, null)?.let { encoded ->
            UnresolvedIncidents.decode(encoded) { e ->
                Log.w(TAG, "unresolved incident unreadable; nothing to resume", e)
            }
        }

    override fun save(incident: UnresolvedIncident): Boolean = written(
        preferences?.let { preferences ->
            preferences.edit()
                .putString(KEY_UNRESOLVED, UnresolvedIncidents.encode(incident))
                .commit()
        } == true,
        "save the unresolved incident",
    )

    override fun clear(): Boolean = written(
        preferences?.let { preferences -> preferences.edit().remove(KEY_UNRESOLVED).commit() } == true,
        "clear the resolved incident",
    )

    private fun written(committed: Boolean, what: String): Boolean {
        if (!committed) Log.w(TAG, "could not $what; the record on disk is now wrong")
        return committed
    }

    internal companion object {
        private const val TAG = "GuardianIncident"

        internal const val FILE_NAME = "guardian-incident"

        private const val KEY_UNRESOLVED = "unresolved-incident"
    }
}
