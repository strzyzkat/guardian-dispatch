package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.health.VitalsRepository
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.data.persistence.ContactRepository
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.dispatch.AlertOutcomeReporter
import com.checkyoursenior.guardian.emergency.dispatch.AlertWakeLock
import com.checkyoursenior.guardian.emergency.dispatch.ContactBook
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import com.checkyoursenior.guardian.emergency.dispatch.DispatchPolicy
import com.checkyoursenior.guardian.emergency.dispatch.IncidentDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.IncidentSnapshotSource
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object IncidentModule {
    @Provides
    @Singleton
    @AlertScope
    fun alertScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun contactBook(repository: ContactRepository): ContactBook = ContactBook { repository.targets() }

    @Provides
    @Singleton
    fun incidentResolver(host: Lazy<EngineHost>): IncidentResolver =
        IncidentResolver { host.get().onIncidentResolved() }

    @Provides
    @Singleton
    fun incidentVitals(
        repository: VitalsRepository,
        @AlertScope scope: CoroutineScope,
    ): IncidentVitals = IncidentVitals(repository, scope)

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun incidentSnapshots(
        locator: IncidentLocator,
        vitals: IncidentVitals,
        battery: BatteryLevelReader,
        deviceProfile: DeviceProfileSource,
        timeSource: TimeSource,
        wallClock: WallClock,
    ): GuardianIncidentSnapshots =
        GuardianIncidentSnapshots(locator, vitals, battery, deviceProfile, timeSource, wallClock)

    @Provides
    @Singleton
    fun incidentSnapshotSource(snapshots: GuardianIncidentSnapshots): IncidentSnapshotSource = snapshots

    @Provides
    @Singleton
    fun refusedFallLog(): RefusedFallLog = RefusedFallLog()

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun incidentCollectors(
        snapshots: GuardianIncidentSnapshots,
        vitals: IncidentVitals,
        locator: IncidentLocator,
        dispatch: DispatchCountdownListener,
        wakeLocks: WakeLockPolicy,
        engine: IncidentResolver,
        refusals: RefusedFallLog,
        unresolved: UnresolvedIncidentStore,
        wallClock: WallClock,
        history: IncidentHistory,
        traces: IncidentTraces,
        windowAlarm: WindowAlarm,
        countdown: CountdownConfig,
    ): IncidentCollectors = IncidentCollectors(
        snapshots, vitals, locator, dispatch, wakeLocks, engine, refusals, unresolved, wallClock,
        history, traces, windowAlarm, countdown,
    )

    @Provides
    @Singleton
    fun incidentHistory(
        repository: IncidentRepository,
        snapshots: GuardianIncidentSnapshots,
        wallClock: WallClock,
        @HistoryScope scope: CoroutineScope,
    ): IncidentHistory = RepositoryIncidentHistory(repository, snapshots, wallClock, scope)

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun dispatchCountdownListener(
        dispatcher: IncidentDispatcher,
        contacts: ContactBook,
        snapshots: IncidentSnapshotSource,
        @AlertScope scope: CoroutineScope,
        wakeLocks: WakeLockPolicy,
        policy: DispatchPolicy,
        locator: IncidentLocator,
        @MainLooper scheduler: Scheduler,
        outcomes: AlertOutcomeReporter,
    ): DispatchCountdownListener = DispatchCountdownListener(
        dispatcher = dispatcher,
        contacts = contacts,
        snapshots = snapshots,
        scope = scope,
        wakeLock = object : AlertWakeLock {
            override fun hold(timeoutNanos: Long) = wakeLocks.hold(WakeReason.DISPATCH, timeoutNanos)

            override fun release() = wakeLocks.release(WakeReason.DISPATCH)
        },
        policy = policy,
        onLocationSent = { incidentId, fix ->
            scheduler.scheduleAfter(0L, "alert-sent") {
                locator.onLocationSent(incidentId, fix?.accuracyMetres)
            }
        },
        outcomes = outcomes,
    )
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class HistoryScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TraceGenerator
