package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.location.DiagnosedLocationProvider
import com.checkyoursenior.guardian.emergency.R
import com.checkyoursenior.guardian.emergency.countdown.CompositeCountdownListener
import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.CountdownPresentation
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.dispatch.AlertMessageFactory
import com.checkyoursenior.guardian.emergency.dispatch.ContactBook
import com.checkyoursenior.guardian.emergency.dispatch.DispatchCountdownListener
import com.checkyoursenior.guardian.emergency.dispatch.IncidentSnapshotSource
import com.checkyoursenior.guardian.emergency.dispatch.SmsSender
import com.checkyoursenior.guardian.emergency.siren.AndroidSirenPlayer
import com.checkyoursenior.guardian.emergency.siren.Siren
import com.checkyoursenior.guardian.emergency.siren.SirenConfig
import com.checkyoursenior.guardian.emergency.siren.SirenCountdownListener
import com.checkyoursenior.guardian.emergency.speech.AndroidSpeaker
import com.checkyoursenior.guardian.emergency.speech.Speaker
import com.checkyoursenior.guardian.emergency.speech.SpeechCountdownListener
import com.checkyoursenior.guardian.emergency.vibration.AndroidVibrationPlayer
import com.checkyoursenior.guardian.emergency.vibration.VibrationCountdownListener
import com.checkyoursenior.guardian.emergency.vibration.VibrationPlayer
import com.checkyoursenior.guardian.engine.detection.GuardianEngineFactory
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.ContactVerification
import com.checkyoursenior.guardian.model.selftest.SelfTest
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MonitorModule {
    @Provides
    @Singleton
    fun timeSource(): TimeSource = ElapsedRealtimeSource()

    @Provides
    @Singleton
    fun engineFactory(): FallDetectionEngineFactory = GuardianEngineFactory()

    @Provides
    @Singleton
    fun engineConfig(sensitivity: SensitivitySettings): EngineConfig =
        EngineConfig.forProfile(sensitivity.profile)

    @Provides
    @Singleton
    fun wakeLockPolicy(@ApplicationContext context: Context, timeSource: TimeSource): WakeLockPolicy =
        WakeLockPolicy(AndroidWakeLockGate(context), timeSource)

    @Provides
    @Singleton
    fun dormancyController(
        @ApplicationContext context: Context,
        settings: DormancySettings,
    ): DormancyController = DormancyController(
        settings = settings,
        platform = AndroidDormancyPlatform(context),
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun engineHost(
        sensorSources: SensorSourceFactory,
        engines: FallDetectionEngineFactory,
        timeSource: TimeSource,
        wakeLocks: WakeLockPolicy,
        dormancy: DormancyController,
        power: PowerDiagnostics,
        sensitivity: SensitivitySettings,
        effects: IncidentEffects,
        location: DiagnosedLocationProvider,
        vitals: VitalsAvailabilityCache,
    ): EngineHost = EngineHost(
        sensorSources = sensorSources,
        engines = engines,
        timeSource = timeSource,
        wakeLocks = wakeLocks,
        dormancy = dormancy,
        power = power,
        configSource = { EngineConfig.forProfile(sensitivity.profile) },
        effects = effects,
        capabilities = { capabilitiesOf(location, vitals.availability) },
    )

    @Provides
    @Singleton
    fun monitorController(host: EngineHost): MonitorController = host

    @Provides
    @Singleton
    fun monitorHealthSource(host: EngineHost): MonitorHealthSource = host

    @Provides
    @Singleton
    fun deviceProfileSource(host: Lazy<EngineHost>): DeviceProfileSource = object : DeviceProfileSource {
        override val deviceProfileId: String get() = host.get().deviceProfileId
    }
}

@Module
@InstallIn(SingletonComponent::class)
object WatchdogModule {
    @Provides
    @Singleton
    fun monitorEnabledStore(@ApplicationContext context: Context): MonitorEnabledStore =
        SharedPreferencesMonitorEnabledStore(context)

    @Provides
    @Singleton
    fun androidWatchdogPlatform(@ApplicationContext context: Context): AndroidWatchdogPlatform =
        AndroidWatchdogPlatform(context)

    @Provides
    fun watchdogPlatform(platform: AndroidWatchdogPlatform): WatchdogPlatform = platform
}

@Module
@InstallIn(SingletonComponent::class)
object PowerModule {
    @Provides
    @Singleton
    fun wallClock(): WallClock = WallClock { System.currentTimeMillis() }

    @Provides
    @Singleton
    fun batteryLevelReader(@ApplicationContext context: Context): BatteryLevelReader =
        AndroidBatteryLevelReader(context)

    @Provides
    @Singleton
    fun powerDiagnostics(
        @ApplicationContext context: Context,
        wallClock: WallClock,
        battery: BatteryLevelReader,
    ): PowerDiagnostics = PowerDiagnostics(
        battery = battery,
        store = SharedPreferencesTierHistogramStore(context),
        wallClock = wallClock,
    )
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainLooper

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AlertScope

@Module
@InstallIn(SingletonComponent::class)
object CountdownModule {
    @Provides
    @Singleton
    fun countdownConfig(alarm: AlarmSettings): CountdownConfig =
        CountdownConfig(durationNanos = alarm.countdownDurationNanos)

    @Provides
    @Singleton
    @MainLooper
    fun countdownScheduler(): Scheduler = HandlerScheduler(Handler(Looper.getMainLooper()))

    @Provides
    @Singleton
    fun sirenPlayer(): AndroidSirenPlayer = AndroidSirenPlayer()

    @Provides
    @Singleton
    fun siren(
        sirenPlayer: AndroidSirenPlayer,
        @MainLooper scheduler: Scheduler,
        timeSource: TimeSource,
        alarm: AlarmSettings,
    ): Siren = Siren(sirenPlayer, scheduler, timeSource) {
        SirenConfig(maxVolume = alarm.sirenMaxVolume)
    }

    @Provides
    @Singleton
    fun androidVibrationPlayer(@ApplicationContext context: Context): AndroidVibrationPlayer =
        AndroidVibrationPlayer(context)

    @Provides
    @Singleton
    fun androidSpeaker(@ApplicationContext context: Context): AndroidSpeaker = AndroidSpeaker(context)

    @Provides
    @Singleton
    fun countdownDownstream(
        siren: Siren,
        vibration: VibrationPlayer,
        speaker: Speaker,
        collectors: IncidentCollectors,
        dispatch: DispatchCountdownListener,
        watch: CountdownWatch,
    ): CompositeCountdownListener = CompositeCountdownListener.of(
        SirenCountdownListener(siren),
        VibrationCountdownListener(vibration),
        SpeechCountdownListener(speaker),
        collectors,
        dispatch,
        watch,
    )

    @Provides
    @Singleton
    fun countdownWatch(): CountdownWatch = CountdownWatch()

    @Provides
    @Singleton
    fun countdownSession(
        @MainLooper scheduler: Scheduler,
        timeSource: TimeSource,
        presentation: CountdownPresentation,
        downstream: CountdownListener,
        alarm: AlarmSettings,
    ): CountdownSession = CountdownSession(
        scheduler = scheduler,
        timeSource = timeSource,
        presentation = presentation,
        downstream = downstream,
        configSource = { CountdownConfig(durationNanos = alarm.countdownDurationNanos) },
    )

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun incidentEffects(
        countdown: CountdownSession,
        wakeLocks: WakeLockPolicy,
        collectors: IncidentCollectors,
        history: IncidentHistory,
        host: Lazy<EngineHost>,
        traces: IncidentTraces,
    ): IncidentEffects = CountdownIncidentEffects(
        countdown = countdown,
        wakeLocks = wakeLocks,
        collectors = collectors,
        history = history,
        traceSource = { centreNanos -> host.get().capture(centreNanos) },
        traces = traces,
    )
}

@Module
@InstallIn(SingletonComponent::class)
object SetupModule {
    @Provides
    @Singleton
    fun setupStore(@ApplicationContext context: Context): SetupStore =
        SharedPreferencesSetupStore(context)

    @Provides
    @Singleton
    fun batteryDrainSource(host: EngineHost): BatteryDrainSource = host

    @Provides
    @Singleton
    fun contactVerification(
        @ApplicationContext context: Context,
        sender: SmsSender,
        contacts: ContactStore,
        wallClock: WallClock,
    ): ContactVerification = GuardianContactVerification(
        sender = sender,
        contacts = contacts,
        wallClock = wallClock,
        message = { context.getString(R.string.alert_sms_verification) },
    )

    @Provides
    @Singleton
    fun sensitivitySettings(@ApplicationContext context: Context): SensitivitySettings =
        SharedPreferencesSensitivitySettings(context)

    @Provides
    @Singleton
    fun alarmSettings(@ApplicationContext context: Context): AlarmSettings =
        SharedPreferencesAlarmSettings(context)

    @Provides
    @Singleton
    fun dormancySettings(@ApplicationContext context: Context): DormancySettings =
        SharedPreferencesDormancySettings(context)

    @Provides
    @Singleton
    fun languageSettings(@ApplicationContext context: Context): LanguageSettings =
        LanguageSettings.forPhone(context)

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun selfTest(
        countdown: CountdownSession,
        collectors: IncidentCollectors,
        watch: CountdownWatch,
        snapshots: IncidentSnapshotSource,
        contacts: ContactBook,
        messages: AlertMessageFactory,
        monitor: MonitorController,
        setup: SetupStore,
        wallClock: WallClock,
    ): SelfTest = GuardianSelfTest(
        countdown = countdown,
        collectors = collectors,
        watch = watch,
        snapshots = snapshots,
        contacts = contacts,
        messages = messages,
        monitor = monitor.state,
        setup = setup,
        wallClock = wallClock,
        seeds = { wallClock.nowMillis().toString() },
    )
}
