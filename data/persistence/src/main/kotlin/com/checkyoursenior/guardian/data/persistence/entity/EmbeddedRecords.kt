package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.VitalsSnapshot

data class GeoFixRecord(
    @ColumnInfo(name = "latitude") val latitude: Double?,
    @ColumnInfo(name = "longitude") val longitude: Double?,
    @ColumnInfo(name = "accuracy_metres") val accuracyMetres: Float?,
    @ColumnInfo(name = "epoch_millis") val epochMillis: Long?,
    @ColumnInfo(name = "altitude_metres") val altitudeMetres: Double?,
    @ColumnInfo(name = "provider") val provider: String?,
    @ColumnInfo(name = "is_stale") val isStale: Boolean?,
)

fun GeoFix.toRecord(): GeoFixRecord = GeoFixRecord(
    latitude = latitude,
    longitude = longitude,
    accuracyMetres = accuracyMetres,
    epochMillis = epochMillis,
    altitudeMetres = altitudeMetres,
    provider = provider,
    isStale = isStale,
)

fun GeoFixRecord.toGeoFix(): GeoFix? {
    val present = listOf(latitude, longitude, accuracyMetres, epochMillis, provider, isStale)
    if (present.all { it == null }) return null
    check(present.none { it == null }) {
        "a partially recorded location: lat=$latitude lon=$longitude acc=$accuracyMetres " +
            "at=$epochMillis provider=$provider stale=$isStale"
    }
    return GeoFix(
        latitude = checkNotNull(latitude),
        longitude = checkNotNull(longitude),
        accuracyMetres = checkNotNull(accuracyMetres),
        epochMillis = checkNotNull(epochMillis),
        altitudeMetres = altitudeMetres,
        provider = checkNotNull(provider),
        isStale = checkNotNull(isStale),
    )
}

data class VitalsRecord(
    @ColumnInfo(name = "heart_rate_before") val heartRateBpmBefore: Int?,
    @ColumnInfo(name = "heart_rate_after") val heartRateBpmAfter: Int?,
    @ColumnInfo(name = "heart_rate_samples_after") val heartRateSamplesAfter: List<Int>,
    @ColumnInfo(name = "steps_in_prior_hour") val stepsInPriorHour: Long?,
    @ColumnInfo(name = "available") val available: Boolean,
    @ColumnInfo(name = "unavailable_reason") val unavailableReason: String?,
)

fun VitalsSnapshot.toRecord(): VitalsRecord = VitalsRecord(
    heartRateBpmBefore = heartRateBpmBefore,
    heartRateBpmAfter = heartRateBpmAfter,
    heartRateSamplesAfter = heartRateSamplesAfter,
    stepsInPriorHour = stepsInPriorHour,
    available = available,
    unavailableReason = unavailableReason,
)

fun VitalsRecord.toVitalsSnapshot(): VitalsSnapshot = VitalsSnapshot(
    heartRateBpmBefore = heartRateBpmBefore,
    heartRateBpmAfter = heartRateBpmAfter,
    heartRateSamplesAfter = heartRateSamplesAfter,
    stepsInPriorHour = stepsInPriorHour,
    available = available,
    unavailableReason = unavailableReason,
)
