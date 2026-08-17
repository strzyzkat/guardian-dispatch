package com.checkyoursenior.guardian.data.persistence.db

import androidx.room.TypeConverter
import com.checkyoursenior.guardian.model.incident.VerdictRecord
import com.checkyoursenior.guardian.model.incident.VerdictRecords

object Converters {
    @TypeConverter
    fun verdictToString(verdict: VerdictRecord): String = VerdictRecords.encode(verdict)

    @TypeConverter
    fun stringToVerdict(encoded: String): VerdictRecord = VerdictRecords.decode(encoded)

    @TypeConverter
    fun intListToString(values: List<Int>): String = values.joinToString(separator = ",")

    @TypeConverter
    fun stringToIntList(encoded: String): List<Int> =
        if (encoded.isEmpty()) {
            emptyList()
        } else {
            encoded.split(",").map { sample ->
                requireNotNull(sample.toIntOrNull()) {
                    "heart_rate_samples_after holds \"$encoded\", which is not a comma-separated run of " +
                        "integers: \"$sample\" is not one"
                }
            }
        }
}
