package com.checkyoursenior.guardian.data.health

import com.checkyoursenior.contract.VitalsSnapshot

enum class VitalsAvailability {
    AVAILABLE,

    NOT_INSTALLED,

    UPDATE_REQUIRED,

    PERMISSION_DENIED,

    UNREACHABLE,
}

interface VitalsRepository {
    suspend fun availability(): VitalsAvailability

    suspend fun read(impactEpochMillis: Long): VitalsSnapshot
}
