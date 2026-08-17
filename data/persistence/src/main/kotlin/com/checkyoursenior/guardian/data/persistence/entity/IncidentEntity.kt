package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.guardian.model.incident.IncidentExportRecord
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.VerdictRecord
import com.checkyoursenior.guardian.model.incident.toRecord
import com.checkyoursenior.guardian.model.incident.toVerdict

@Entity(
    tableName = IncidentEntity.TABLE,
    indices = [
        Index(value = ["detected_at_epoch_millis"]),
        Index(value = ["outcome", "detected_at_epoch_millis"]),
    ],
)
data class IncidentEntity(

    @PrimaryKey
    @ColumnInfo(name = "incident_id")
    val incidentId: String,

    @ColumnInfo(name = "outcome")
    val outcome: String,

    @ColumnInfo(name = "detected_at_epoch_millis")
    val detectedAtEpochMillis: Long,

    @ColumnInfo(name = "impact_epoch_millis")
    val impactEpochMillis: Long,

    @ColumnInfo(name = "verdict")
    val verdict: VerdictRecord,

    @Embedded(prefix = "loc_")
    val location: GeoFixRecord?,

    @Embedded(prefix = "vitals_")
    val vitals: VitalsRecord,

    @ColumnInfo(name = "battery_percent")
    val batteryPercent: Int,

    @ColumnInfo(name = "device_profile_id")
    val deviceProfileId: String,

    @ColumnInfo(name = "trace_path")
    val tracePath: String?,

    @ColumnInfo(name = "live_incident_id")
    val liveIncidentId: String? = null,

    @ColumnInfo(name = "refusal_reason")
    val refusalReason: String? = null,
) {
    companion object {
        const val TABLE: String = "incidents"
    }
}

fun IncidentSnapshot.toEntity(
    outcome: IncidentOutcome,
    detectedAtEpochMillis: Long,
    liveIncidentId: String? = null,
    refusalReason: String? = null,
): IncidentEntity = IncidentEntity(
    incidentId = incidentId,
    outcome = outcome.name,
    detectedAtEpochMillis = detectedAtEpochMillis,
    impactEpochMillis = impactEpochMillis,
    verdict = verdict.toRecord(),
    location = location?.toRecord(),
    vitals = vitals.toRecord(),
    batteryPercent = batteryPercent,
    deviceProfileId = deviceProfileId,
    tracePath = tracePath,
    liveIncidentId = liveIncidentId,
    refusalReason = refusalReason,
)

fun IncidentEntity.outcomeOrNull(): IncidentOutcome? =
    IncidentOutcome.entries.firstOrNull { it.name == outcome }

fun IncidentEntity.toSnapshot(): IncidentSnapshot = IncidentSnapshot(
    incidentId = incidentId,
    verdict = verdict.toVerdict(),
    impactEpochMillis = impactEpochMillis,
    location = location?.toGeoFix(),
    vitals = vitals.toVitalsSnapshot(),
    batteryPercent = batteryPercent,
    deviceProfileId = deviceProfileId,
    tracePath = tracePath,
)

fun IncidentEntity.toExportRecord(traceFileName: String? = tracePath?.substringAfterLast('/')): IncidentExportRecord =
    IncidentExportRecord(
        incidentId = incidentId,
        outcome = outcome,
        detectedAtEpochMillis = detectedAtEpochMillis,
        impactEpochMillis = impactEpochMillis,
        verdict = verdict,
        deviceProfileId = deviceProfileId,
        batteryPercent = batteryPercent,
        traceFileName = traceFileName,
    )
