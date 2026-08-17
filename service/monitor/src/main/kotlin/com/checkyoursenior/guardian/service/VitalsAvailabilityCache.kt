package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.data.health.VitalsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VitalsAvailabilityCache @Inject constructor(private val vitals: VitalsRepository) {
    @Volatile
    private var last: VitalsAvailability? = null

    val availability: VitalsAvailability? get() = last

    suspend fun refresh() {
        last = vitals.availability()
    }
}

interface VitalsAvailabilityOwner {
    val vitalsAvailability: VitalsAvailabilityCache
}
