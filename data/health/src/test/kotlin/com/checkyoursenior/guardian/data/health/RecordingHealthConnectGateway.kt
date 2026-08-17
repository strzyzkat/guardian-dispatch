package com.checkyoursenior.guardian.data.health

import kotlinx.coroutines.delay

internal class RecordingHealthConnectGateway : HealthConnectGateway {
    var status: HealthConnectStatus = HealthConnectStatus.AVAILABLE
    var granted: Set<String> = HealthPermissions.REQUESTED
    var heartRate: List<HeartRateReading> = emptyList()
    var steps: Long? = null

    var answerDelayMillis: Long = 0L

    var throwOnRead: RuntimeException? = null

    val log: MutableList<String> = mutableListOf()

    var heartRateWindow: VitalsWindow? = null
        private set

    var stepsWindow: VitalsWindow? = null
        private set

    override fun status(): HealthConnectStatus {
        log += "status"
        return status
    }

    override suspend fun grantedPermissions(): Set<String> {
        log += "grantedPermissions"
        answer()
        return granted
    }

    override suspend fun readHeartRate(window: VitalsWindow): List<HeartRateReading> {
        log += "readHeartRate"
        heartRateWindow = window
        answer()
        return heartRate
    }

    override suspend fun readSteps(window: VitalsWindow): Long? {
        log += "readSteps"
        stepsWindow = window
        answer()
        return steps
    }

    private suspend fun answer() {
        if (answerDelayMillis > 0) delay(answerDelayMillis)
        throwOnRead?.let { throw it }
    }
}
