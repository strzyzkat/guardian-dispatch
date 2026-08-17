package com.checkyoursenior.guardian.service

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.checkyoursenior.guardian.model.power.TierHistogramRecord
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

interface TierHistogramStore {
    fun load(): TierHistogramRecord

    fun save(record: TierHistogramRecord)
}

class SharedPreferencesTierHistogramStore(context: Context) : TierHistogramStore {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override fun load(): TierHistogramRecord {
        val encoded = preferences.getString(KEY_HISTOGRAM, null) ?: return TierHistogramRecord()
        return try {
            JSON.decodeFromString(TierHistogramRecord.serializer(), encoded)
        } catch (e: SerializationException) {
            Log.w(TAG, "tier histogram unreadable; starting a fresh window", e)
            TierHistogramRecord()
        }
    }

    override fun save(record: TierHistogramRecord) {
        val encoded = JSON.encodeToString(TierHistogramRecord.serializer(), record)
        preferences.edit { putString(KEY_HISTOGRAM, encoded) }
    }

    private companion object {
        const val TAG = "GuardianPower"
        const val FILE_NAME = "guardian-monitor"
        const val KEY_HISTOGRAM = "tier-histogram"

        val JSON = Json { ignoreUnknownKeys = true }
    }
}
