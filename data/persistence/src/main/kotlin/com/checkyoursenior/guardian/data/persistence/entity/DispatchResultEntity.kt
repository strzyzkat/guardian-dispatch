package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget

@Entity(
    tableName = DispatchResultEntity.TABLE,
    foreignKeys = [
        ForeignKey(
            entity = IncidentEntity::class,
            parentColumns = ["incident_id"],
            childColumns = ["incident_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["incident_id", "attempted_at_epoch_millis"]),
    ],
)
data class DispatchResultEntity(

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "incident_id")
    val incidentId: String,

    @ColumnInfo(name = "alert_kind")
    val alertKind: String,

    @Embedded(prefix = "target_")
    val target: DispatchTargetRecord,

    @ColumnInfo(name = "success")
    val success: Boolean,

    @ColumnInfo(name = "detail")
    val detail: String,

    @ColumnInfo(name = "attempted_at_epoch_millis")
    val attemptedAtEpochMillis: Long,

    @ColumnInfo(name = "attempt_number")
    val attemptNumber: Int,

    @ColumnInfo(name = "reason", defaultValue = UNKNOWN_REASON)
    val reason: String = UNKNOWN_REASON,
) {
    companion object {
        const val TABLE: String = "dispatch_results"

        const val UNKNOWN_REASON: String = "UNKNOWN"
    }
}

data class DispatchTargetRecord(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "channel") val channel: String,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "priority") val priority: Int,
)

fun DispatchResult.toEntity(
    incidentId: String,
    alertKind: String,
    attemptNumber: Int,
    reason: String = DispatchResultEntity.UNKNOWN_REASON,
): DispatchResultEntity = DispatchResultEntity(
    incidentId = incidentId,
    alertKind = alertKind,
    reason = reason,
    target = DispatchTargetRecord(
        id = target.id,
        displayName = target.displayName,
        channel = target.channel.name,
        address = target.address,
        priority = target.priority,
    ),
    success = success,
    detail = detail,
    attemptedAtEpochMillis = attemptedAtEpochMillis,
    attemptNumber = attemptNumber,
)

fun DispatchResultEntity.toDispatchResult(): DispatchResult? {
    val resolved = DispatchChannel.entries.firstOrNull { it.name == target.channel } ?: return null
    return DispatchResult(
        target = DispatchTarget(
            id = target.id,
            displayName = target.displayName,
            channel = resolved,
            address = target.address,
            priority = target.priority,
        ),
        success = success,
        detail = detail,
        attemptedAtEpochMillis = attemptedAtEpochMillis,
    )
}
