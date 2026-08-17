package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TraceModule {
    @Provides
    @Singleton
    @HistoryScope
    fun historyScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Provides
    @Singleton
    fun incidentTraces(
        store: TraceFileStore,
        history: IncidentHistory,
        snapshots: GuardianIncidentSnapshots,
        wallClock: WallClock,
        @TraceGenerator generator: String,
        @HistoryScope scope: CoroutineScope,
    ): IncidentTraces = StoredIncidentTraces(store, history, snapshots, wallClock, generator, scope)

    @Provides
    @Singleton
    @TraceGenerator
    fun traceGenerator(@ApplicationContext context: Context): String {
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
        return "guardian-app/${version ?: UNKNOWN_VERSION}"
    }

    private const val UNKNOWN_VERSION = "unknown"
}
