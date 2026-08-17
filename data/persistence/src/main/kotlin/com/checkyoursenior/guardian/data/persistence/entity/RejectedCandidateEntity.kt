package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.model.incident.VerdictRecord
import com.checkyoursenior.guardian.model.incident.toRecord
import com.checkyoursenior.guardian.model.incident.toVerdict

@Entity(
    tableName = RejectedCandidateEntity.TABLE,
    indices = [
        Index(value = ["rejected_at_epoch_millis"]),
        Index(value = ["suppression_reason"]),
    ],
)
data class RejectedCandidateEntity(

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "rejected_at_epoch_millis")
    val rejectedAtEpochMillis: Long,

    @ColumnInfo(name = "suppression_reason")
    val suppressionReason: String?,

    @ColumnInfo(name = "verdict")
    val verdict: VerdictRecord,

    @ColumnInfo(name = "trace_path")
    val tracePath: String?,
) {
    companion object {
        const val TABLE: String = "rejected_candidates"

        const val RETAINED_ROWS: Int = 20
    }
}

fun FallVerdict.toRejectedCandidateEntity(
    rejectedAtEpochMillis: Long,
    tracePath: String? = null,
): RejectedCandidateEntity = RejectedCandidateEntity(
    rejectedAtEpochMillis = rejectedAtEpochMillis,
    suppressionReason = suppressionReason?.name,
    verdict = toRecord(),
    tracePath = tracePath,
)

fun RejectedCandidateEntity.suppressionReasonOrNull(): SuppressionReason? =
    SuppressionReason.entries.firstOrNull { it.name == suppressionReason }

fun RejectedCandidateEntity.toVerdict(): FallVerdict = verdict.toVerdict()
