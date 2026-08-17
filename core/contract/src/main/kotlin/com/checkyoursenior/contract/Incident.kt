package com.checkyoursenior.contract

data class GeoFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMetres: Float,

    val epochMillis: Long,
    val altitudeMetres: Double? = null,
    val provider: String = "unknown",

    val isStale: Boolean = false,
)

data class VitalsSnapshot(
    val heartRateBpmBefore: Int? = null,
    val heartRateBpmAfter: Int? = null,
    val heartRateSamplesAfter: List<Int> = emptyList(),
    val stepsInPriorHour: Long? = null,
    val available: Boolean = false,
    val unavailableReason: String? = null,
)

data class IncidentSnapshot(
    val incidentId: String,
    val verdict: FallVerdict,

    val impactEpochMillis: Long,
    val location: GeoFix?,
    val vitals: VitalsSnapshot,
    val batteryPercent: Int,
    val deviceProfileId: String,

    val tracePath: String? = null,
)

enum class DispatchChannel { LOCAL_ALARM, SMS, PUSH_TO_CAREGIVER, PHONE_CALL, WEBHOOK }

data class DispatchTarget(
    val id: String,
    val displayName: String,
    val channel: DispatchChannel,

    val address: String,
    val priority: Int = 0,
)

data class DispatchResult(
    val target: DispatchTarget,
    val success: Boolean,
    val detail: String,
    val attemptedAtEpochMillis: Long,
)

interface EmergencyDispatcher {
    suspend fun dispatch(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
    ): List<DispatchResult>
}
