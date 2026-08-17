package com.checkyoursenior.guardian.data.health

import com.checkyoursenior.contract.VitalsSnapshot
import kotlinx.coroutines.CompletableDeferred

internal class FakeVitalsRepository : VitalsRepository {
    var availability: VitalsAvailability = VitalsAvailability.AVAILABLE

    var snapshot: VitalsSnapshot = VitalsSnapshot(available = true)

    val readsAt: MutableList<Long> = mutableListOf()

    var suspendsUntil: CompletableDeferred<Unit>? = null

    override suspend fun availability(): VitalsAvailability = availability

    override suspend fun read(impactEpochMillis: Long): VitalsSnapshot {
        readsAt += impactEpochMillis
        val answer = answerNow()
        suspendsUntil?.await()
        return answer
    }

    private fun answerNow(): VitalsSnapshot = when (availability) {
        VitalsAvailability.AVAILABLE -> snapshot
        VitalsAvailability.NOT_INSTALLED ->
            vitalsUnavailable(HealthConnectVitalsRepository.NOT_INSTALLED)
        VitalsAvailability.UPDATE_REQUIRED ->
            vitalsUnavailable(HealthConnectVitalsRepository.UPDATE_REQUIRED)
        VitalsAvailability.PERMISSION_DENIED ->
            vitalsUnavailable(HealthConnectVitalsRepository.PERMISSION_DENIED)
        VitalsAvailability.UNREACHABLE ->
            vitalsUnavailable(HealthConnectVitalsRepository.TIMED_OUT)
    }
}
