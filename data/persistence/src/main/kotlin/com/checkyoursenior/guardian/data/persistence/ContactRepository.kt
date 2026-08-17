package com.checkyoursenior.guardian.data.persistence

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.toDispatchTarget

fun interface ContactRepository {
    suspend fun targets(): List<DispatchTarget>

    companion object {
        val None: ContactRepository = ContactRepository {
            error("no ContactRepository is wired: has nobody to tell and this is not an empty list")
        }
    }
}

class RoomContactRepository(private val database: GuardianDatabase) : ContactRepository {
    override suspend fun targets(): List<DispatchTarget> =
        database.contacts().all().mapNotNull { it.toDispatchTarget() }
}
