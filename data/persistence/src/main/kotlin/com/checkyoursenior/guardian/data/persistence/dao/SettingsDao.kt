package com.checkyoursenior.guardian.data.persistence.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.checkyoursenior.guardian.data.persistence.entity.SettingsEntity

@Dao
interface SettingsDao {
    @Upsert
    suspend fun save(settings: SettingsEntity)

    @Query("SELECT * FROM settings WHERE id = :id")
    suspend fun load(id: Int = SettingsEntity.SINGLETON_ID): SettingsEntity?

    @Query("DELETE FROM settings")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM settings")
    suspend fun count(): Int
}
