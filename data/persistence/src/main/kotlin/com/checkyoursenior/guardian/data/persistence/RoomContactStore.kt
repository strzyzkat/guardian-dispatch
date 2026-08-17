package com.checkyoursenior.guardian.data.persistence

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity
import com.checkyoursenior.guardian.data.persistence.entity.toContactEntity
import com.checkyoursenior.guardian.data.persistence.entity.toDispatchTarget
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.SavedContact

class RoomContactStore(
    private val database: GuardianDatabase,
    private val wallClock: WallClock,
) : ContactStore {
    override suspend fun contacts(): List<SavedContact> =
        database.contacts().all().mapNotNull { row ->
            row.toDispatchTarget()?.let { SavedContact(it, row.verifiedAtEpochMillis) }
        }

    override suspend fun add(target: DispatchTarget) {
        val entity = target.toContactEntity(wallClock.nowMillis())
        val dao = database.contacts()
        val existing = dao.byId(target.id)
        dao.upsert(
            entity.copy(
                priority = existing?.priority ?: nextPriority(dao.all()),
                verifiedAtEpochMillis = existing?.verifiedAtEpochMillis,
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: entity.createdAtEpochMillis,
            ),
        )
    }

    override suspend fun remove(contactId: String): Boolean =
        database.contacts().deleteById(contactId) > 0

    override suspend fun reorder(contactIds: List<String>) {
        val dao = database.contacts()
        val current = dao.all()
        val byId = current.associateBy { it.contactId }
        val named = contactIds.mapNotNull { byId[it] }
        val rest = current.filterNot { it.contactId in contactIds }
        dao.upsertAll((named + rest).mapIndexed { index, row -> row.copy(priority = index) })
    }

    override suspend fun markVerified(contactId: String, atEpochMillis: Long): Boolean =
        database.contacts().markVerified(contactId, atEpochMillis) > 0

    private fun nextPriority(existing: List<ContactEntity>): Int =
        (existing.maxOfOrNull { it.priority } ?: -1) + 1
}
