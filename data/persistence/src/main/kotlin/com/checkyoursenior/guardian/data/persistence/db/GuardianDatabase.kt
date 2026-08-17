package com.checkyoursenior.guardian.data.persistence.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.checkyoursenior.guardian.data.persistence.dao.ContactDao
import com.checkyoursenior.guardian.data.persistence.dao.DispatchResultDao
import com.checkyoursenior.guardian.data.persistence.dao.IncidentDao
import com.checkyoursenior.guardian.data.persistence.dao.RejectedCandidateDao
import com.checkyoursenior.guardian.data.persistence.dao.SettingsDao
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity
import com.checkyoursenior.guardian.data.persistence.entity.DispatchResultEntity
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.RejectedCandidateEntity
import com.checkyoursenior.guardian.data.persistence.entity.SettingsEntity

@Database(
    entities = [
        IncidentEntity::class,
        ContactEntity::class,
        DispatchResultEntity::class,
        RejectedCandidateEntity::class,
        SettingsEntity::class,
    ],
    version = GuardianDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class GuardianDatabase : RoomDatabase() {
    abstract fun incidents(): IncidentDao

    abstract fun contacts(): ContactDao

    abstract fun dispatchResults(): DispatchResultDao

    abstract fun rejectedCandidates(): RejectedCandidateDao

    abstract fun settings(): SettingsDao

    companion object {
        const val VERSION: Int = 3

        const val FILE_NAME: String = "guardian.db"

        val MIGRATIONS: List<Migration> = listOf(MIGRATION_1_2, MIGRATION_2_3)

        fun build(
            context: Context,
            openHelperFactory: SupportSQLiteOpenHelper.Factory?,
        ): GuardianDatabase = Room
            .databaseBuilder(context, GuardianDatabase::class.java, FILE_NAME)
            .apply { openHelperFactory?.let { openHelperFactory(it) } }
            .apply { MIGRATIONS.forEach { addMigrations(it) } }
            .build()
    }
}

@Suppress("MagicNumber")
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE ${DispatchResultEntity.TABLE} " +
                "ADD COLUMN reason TEXT NOT NULL DEFAULT 'UNKNOWN'",
        )
    }
}

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ${IncidentEntity.TABLE} ADD COLUMN live_incident_id TEXT")
        db.execSQL("ALTER TABLE ${IncidentEntity.TABLE} ADD COLUMN refusal_reason TEXT")
    }
}
