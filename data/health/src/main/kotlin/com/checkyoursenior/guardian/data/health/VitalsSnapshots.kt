package com.checkyoursenior.guardian.data.health

import com.checkyoursenior.contract.VitalsSnapshot

internal fun vitalsFrom(
    impactEpochMillis: Long,
    readings: List<HeartRateReading>,
    stepsInPriorHour: Long?,
): VitalsSnapshot {
    val ordered = readings.sortedBy { it.epochMillis }
    val after = ordered.filter { it.epochMillis > impactEpochMillis }
    return VitalsSnapshot(
        heartRateBpmBefore = ordered.lastOrNull { it.epochMillis <= impactEpochMillis }?.bpm,
        heartRateBpmAfter = after.lastOrNull()?.bpm,
        heartRateSamplesAfter = after.map { it.bpm },
        stepsInPriorHour = stepsInPriorHour,
        available = true,
        unavailableReason = null,
    )
}

fun vitalsUnavailable(reason: String): VitalsSnapshot =
    VitalsSnapshot(available = false, unavailableReason = reason)
