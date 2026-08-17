package com.checkyoursenior.guardian.data.health

internal enum class HealthConnectStatus { AVAILABLE, NOT_INSTALLED, UPDATE_REQUIRED }

internal interface HealthConnectGateway {
    fun status(): HealthConnectStatus

    suspend fun grantedPermissions(): Set<String>

    suspend fun readHeartRate(window: VitalsWindow): List<HeartRateReading>

    suspend fun readSteps(window: VitalsWindow): Long?
}
