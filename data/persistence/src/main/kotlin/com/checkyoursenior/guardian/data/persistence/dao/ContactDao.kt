package com.checkyoursenior.guardian.data.persistence.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity

@Dao
interface ContactDao {
    @Upsert
    suspend fun upsert(contact: ContactEntity)

    @Upsert
    suspend fun upsertAll(contacts: List<ContactEntity>)

    @Query("DELETE FROM contacts WHERE contact_id = :contactId")
    suspend fun deleteById(contactId: String): Int

    @Query("SELECT * FROM contacts ORDER BY priority ASC, contact_id ASC")
    suspend fun all(): List<ContactEntity>

    @Query("SELECT * FROM contacts WHERE contact_id = :contactId")
    suspend fun byId(contactId: String): ContactEntity?

    @Query("UPDATE contacts SET verified_at_epoch_millis = :atEpochMillis WHERE contact_id = :contactId")
    suspend fun markVerified(contactId: String, atEpochMillis: Long): Int

    @Query("DELETE FROM contacts")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM contacts")
    suspend fun count(): Int
}
