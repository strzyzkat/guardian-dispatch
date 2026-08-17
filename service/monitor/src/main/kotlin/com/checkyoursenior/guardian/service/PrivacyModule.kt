package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.DatabaseWipe
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.RoomDatabaseWipe
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PrivacyModule {
    @Provides
    @Singleton
    fun guardianDataRetention(
        repository: IncidentRepository,
        traces: TraceFileStore,
        wallClock: WallClock,
    ): GuardianDataRetention = GuardianDataRetention(repository, traces, wallClock)

    @Provides
    @Singleton
    fun dataRetention(retention: GuardianDataRetention): DataRetention = retention

    @Provides
    @Singleton
    fun androidRetentionSchedule(@ApplicationContext context: Context): AndroidRetentionSchedule =
        AndroidRetentionSchedule(context)

    @Provides
    fun retentionSchedule(schedule: AndroidRetentionSchedule): RetentionSchedule = schedule

    @Provides
    @Singleton
    fun databaseWipe(database: GuardianDatabase): DatabaseWipe = RoomDatabaseWipe(database)

    @Provides
    @Singleton
    fun preferenceFiles(@ApplicationContext context: Context): PreferenceFiles =
        AndroidPreferenceFiles(context)

    @Provides
    @Singleton
    fun exportFiles(@ApplicationContext context: Context): ExportFiles =
        AndroidExportFiles(context, context.packageName + AndroidExportFiles.AUTHORITY_SUFFIX)

    @Provides
    fun incidentExport(
        incidents: IncidentRepository,
        traces: TraceFileStore,
        files: ExportFiles,
    ): IncidentExport = IncidentExport(incidents, traces, files)

    @Provides
    fun dataWipe(
        countdown: CountdownSession,
        controller: MonitorController,
        database: DatabaseWipe,
        traces: TraceFileStore,
        preferences: PreferenceFiles,
    ): DataWipe = DataWipe(countdown, controller, database, traces, preferences)
}
