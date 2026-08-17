package com.checkyoursenior.guardian.model.incident

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class IncidentExportRecord(
    val format: Int = FORMAT_VERSION,
    val incidentId: String,
    val outcome: String,
    val detectedAtEpochMillis: Long,
    val impactEpochMillis: Long,
    val verdict: VerdictRecord,
    val deviceProfileId: String,
    val batteryPercent: Int,
    val traceFileName: String?,
) {
    companion object {
        const val FORMAT_VERSION: Int = 1

        const val MIME_TYPE: String = "application/json"
    }
}

object IncidentExportRecords {
    private val JSON = Json {
        ignoreUnknownKeys = true
        allowSpecialFloatingPointValues = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(record: IncidentExportRecord): String =
        JSON.encodeToString(IncidentExportRecord.serializer(), record)

    fun decode(encoded: String): IncidentExportRecord =
        JSON.decodeFromString(IncidentExportRecord.serializer(), encoded)
}
