package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.data.health.HealthConnectVitalsRepository
import com.checkyoursenior.guardian.data.location.DiagnosedLocationProvider
import com.checkyoursenior.guardian.emergency.countdown.CompositeCountdownListener
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.dispatch.AndroidAlertOutcomeReporter
import com.checkyoursenior.guardian.emergency.dispatch.CompositeEmergencyDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import com.checkyoursenior.guardian.emergency.siren.AndroidSirenPlayer
import com.checkyoursenior.guardian.emergency.speech.AndroidSpeaker
import com.checkyoursenior.guardian.emergency.speech.Speaker
import com.checkyoursenior.guardian.emergency.vibration.AndroidVibrationPlayer
import com.checkyoursenior.guardian.emergency.vibration.VibrationPlayer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions")
object DiagnosticsComponentsModule {
    @Provides
    @IntoSet
    fun sirenDiagnostics(player: AndroidSirenPlayer): DiagnosedComponent = player

    @Provides
    @IntoSet
    fun vibrationDiagnostics(player: AndroidVibrationPlayer): DiagnosedComponent = player

    @Provides
    @IntoSet
    fun speechDiagnostics(speaker: AndroidSpeaker): DiagnosedComponent = speaker

    @Provides
    @IntoSet
    fun countdownEffectsDiagnostics(listener: CompositeCountdownListener): DiagnosedComponent = listener

    @Provides
    @IntoSet
    fun dispatchDiagnostics(listener: DispatchCountdownListener): DiagnosedComponent = listener

    @Provides
    @IntoSet
    fun alertOutcomeDiagnostics(reporter: AndroidAlertOutcomeReporter): DiagnosedComponent = reporter

    @Provides
    @IntoSet
    fun incidentRecordDiagnostics(collectors: IncidentCollectors): DiagnosedComponent = collectors

    @Provides
    @IntoSet
    fun retentionDiagnostics(schedule: AndroidRetentionSchedule): DiagnosedComponent = schedule

    @Provides
    @IntoSet
    fun vitalsDiagnostics(repository: HealthConnectVitalsRepository): DiagnosedComponent = repository

    @Provides
    @IntoSet
    fun dispatcherDiagnostics(dispatcher: CompositeEmergencyDispatcher): DiagnosedComponent = dispatcher

    @Provides
    @IntoSet
    fun statePublishingDiagnostics(diagnostics: ServiceDiagnostics): DiagnosedComponent = diagnostics.publishing

    @Provides
    @IntoSet
    fun foregroundDiagnostics(diagnostics: ServiceDiagnostics): DiagnosedComponent = diagnostics.foreground

    @Provides
    @IntoSet
    fun notificationDiagnostics(notifications: MonitorNotifications): DiagnosedComponent = notifications

    @Provides
    @IntoSet
    fun watchdogAlarmDiagnostics(platform: AndroidWatchdogPlatform): DiagnosedComponent = platform

    @Provides
    @IntoSet
    fun windowAlarmDiagnostics(alarm: AndroidWindowAlarm): DiagnosedComponent = alarm

    @Provides
    @IntoSet
    fun locationDiagnostics(provider: DiagnosedLocationProvider): DiagnosedComponent = provider

    @Provides
    @IntoSet
    fun retentionSweepDiagnostics(retention: GuardianDataRetention): DiagnosedComponent = retention
}

@Module
@InstallIn(SingletonComponent::class)
object DiagnosticsSeamsModule {
    @Provides
    @Singleton
    fun monitorNotifications(@ApplicationContext context: Context): MonitorNotifications =
        MonitorNotifications(context)

    @Provides
    fun vibrationPlayer(player: AndroidVibrationPlayer): VibrationPlayer = player

    @Provides
    fun speaker(speaker: AndroidSpeaker): Speaker = speaker

    @Provides
    fun countdownListener(downstream: CompositeCountdownListener): CountdownListener = downstream
}
