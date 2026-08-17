package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.ContactRepository
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.RejectionRepository
import com.checkyoursenior.guardian.data.persistence.RoomContactRepository
import com.checkyoursenior.guardian.data.persistence.RoomContactStore
import com.checkyoursenior.guardian.data.persistence.RoomIncidentRepository
import com.checkyoursenior.guardian.data.persistence.RoomRejectionRepository
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.security.DatabasePassphrase
import com.checkyoursenior.guardian.data.persistence.security.KeystoreSecurePreferences
import com.checkyoursenior.guardian.data.persistence.security.SecurePreferences
import com.checkyoursenior.guardian.data.persistence.security.SqlCipherOpenHelperFactory
import com.checkyoursenior.guardian.data.persistence.security.StoredDatabasePassphrase
import com.checkyoursenior.guardian.data.persistence.trace.ImutTraceWriter
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.model.contacts.ContactStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PersistenceModule {
    @Provides
    @Singleton
    fun securePreferences(@ApplicationContext context: Context): SecurePreferences =
        KeystoreSecurePreferences(context)

    @Provides
    @Singleton
    fun databasePassphrase(securePreferences: SecurePreferences): DatabasePassphrase =
        StoredDatabasePassphrase(securePreferences)

    @Provides
    @Singleton
    fun guardianDatabase(
        @ApplicationContext context: Context,
        passphrase: DatabasePassphrase,
    ): GuardianDatabase =
        GuardianDatabase.build(context, SqlCipherOpenHelperFactory(passphrase))

    @Provides
    @Singleton
    fun traceFileStore(
        @ApplicationContext context: Context,
        wallClock: WallClock,
    ): TraceFileStore = TraceFileStore(
        root = File(context.filesDir, TRACE_DIRECTORY),
        writer = ImutTraceWriter(),
        wallClock = wallClock,
    )

    @Provides
    @Singleton
    fun incidentRepository(database: GuardianDatabase): IncidentRepository =
        RoomIncidentRepository(database)

    @Provides
    @Singleton
    fun contactRepository(database: GuardianDatabase): ContactRepository =
        RoomContactRepository(database)

    @Provides
    @Singleton
    fun contactStore(database: GuardianDatabase, wallClock: WallClock): ContactStore =
        RoomContactStore(database, wallClock)

    @Provides
    @Singleton
    fun incidentJournal(repository: IncidentRepository): IncidentJournal = RoomIncidentJournal(repository)

    @Provides
    @Singleton
    fun diagnosticsJournal(
        host: EngineHost,
        rejections: RejectionRepository,
        components: Set<@JvmSuppressWildcards DiagnosedComponent>,
        incidents: IncidentRepository,
        refusedFalls: RefusedFallLog,
    ): DiagnosticsJournal =
        GuardianDiagnosticsJournal(host, rejections, incidents, components, refusedFalls)

    @Provides
    @Singleton
    fun rejectionRepository(database: GuardianDatabase): RejectionRepository =
        RoomRejectionRepository(database)

    const val TRACE_DIRECTORY: String = "traces"
}
