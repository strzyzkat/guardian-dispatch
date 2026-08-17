package com.checkyoursenior.guardian.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = SettingsEntity.TABLE)
data class SettingsEntity(

    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,

    @ColumnInfo(name = "sensitivity_profile")
    val sensitivityProfile: String,

    @ColumnInfo(name = "countdown_seconds")
    val countdownSeconds: Int,

    @ColumnInfo(name = "siren_volume_percent")
    val sirenVolumePercent: Int,

    @ColumnInfo(name = "dormancy_enabled")
    val dormancyEnabled: Boolean,

    @ColumnInfo(name = "monitoring_enabled")
    val monitoringEnabled: Boolean,

    @ColumnInfo(name = "language_tag")
    val languageTag: String?,

    @ColumnInfo(name = "subject_name")
    val subjectName: String?,
) {
    companion object {
        const val TABLE: String = "settings"

        const val SINGLETON_ID: Int = 0
    }
}
