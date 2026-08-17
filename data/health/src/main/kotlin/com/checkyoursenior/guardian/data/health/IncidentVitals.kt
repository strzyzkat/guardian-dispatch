package com.checkyoursenior.guardian.data.health

import com.checkyoursenior.contract.VitalsSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

class IncidentVitals(
    private val repository: VitalsRepository,
    private val scope: CoroutineScope,
) {
    private val generation = AtomicLong()

    @Volatile
    var snapshot: VitalsSnapshot = NOT_READ
        private set

    fun start(impactEpochMillis: Long) {
        val armed = generation.incrementAndGet()
        snapshot = NOT_READ
        scope.launch {
            val read = repository.read(impactEpochMillis)
            if (generation.get() == armed) snapshot = read
        }
    }

    companion object {
        val NOT_READ: VitalsSnapshot = VitalsSnapshot(
            available = false,
            unavailableReason = "the vitals read had not finished when the alert went out",
        )
    }
}
