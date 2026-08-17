package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.EmergencyDispatcher
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.emergency.dispatch.AlertMessageFactory
import com.checkyoursenior.guardian.emergency.dispatch.AlertNotifier
import com.checkyoursenior.guardian.emergency.dispatch.AlertOutcomeReporter
import com.checkyoursenior.guardian.emergency.dispatch.AndroidAlertMessages
import com.checkyoursenior.guardian.emergency.dispatch.AndroidAlertNotifier
import com.checkyoursenior.guardian.emergency.dispatch.AndroidAlertOutcomeReporter
import com.checkyoursenior.guardian.emergency.dispatch.AndroidSmsSender
import com.checkyoursenior.guardian.emergency.dispatch.CompositeEmergencyDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.DispatchDelay
import com.checkyoursenior.guardian.emergency.dispatch.DispatchPolicy
import com.checkyoursenior.guardian.emergency.dispatch.DispatchRecorder
import com.checkyoursenior.guardian.emergency.dispatch.IncidentDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.LocalAlarmDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.NotificationDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.SmsDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.SmsSender
import com.checkyoursenior.guardian.emergency.siren.Siren
import com.checkyoursenior.guardian.emergency.vibration.VibrationPlayer
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DispatchModule {
    @Provides
    @Singleton
    fun dispatchPolicy(): DispatchPolicy = DispatchPolicy()

    @Provides
    @Singleton
    fun alertMessages(
        @ApplicationContext context: Context,
        alarm: AlarmSettings,
    ): AlertMessageFactory =
        AndroidAlertMessages(context, countdownSeconds = { alarm.countdownSeconds })

    @Provides
    @Singleton
    fun smsSender(@ApplicationContext context: Context): SmsSender = AndroidSmsSender(context)

    @Provides
    @Singleton
    fun alertNotifier(@ApplicationContext context: Context): AlertNotifier = AndroidAlertNotifier(context)

    @Provides
    @Singleton
    fun androidAlertOutcomeReporter(@ApplicationContext context: Context): AndroidAlertOutcomeReporter =
        AndroidAlertOutcomeReporter(context)

    @Provides
    fun alertOutcomeReporter(reporter: AndroidAlertOutcomeReporter): AlertOutcomeReporter = reporter

    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun incidentDispatcher(
        siren: Siren,
        vibration: VibrationPlayer,
        @MainLooper scheduler: Scheduler,
        smsSender: SmsSender,
        notifier: AlertNotifier,
        messages: AlertMessageFactory,
        timeSource: TimeSource,
        wallClock: WallClock,
        policy: DispatchPolicy,
        history: Lazy<IncidentHistory>,
    ): CompositeEmergencyDispatcher = CompositeEmergencyDispatcher(
        channels = mapOf(
            DispatchChannel.LOCAL_ALARM to LocalAlarmDispatcher(siren, vibration, scheduler),
            DispatchChannel.SMS to SmsDispatcher(smsSender, messages),
        ),
        timeSource = timeSource,
        wallClock = wallClock,
        fallback = NotificationDispatcher(notifier, messages),
        delay = DispatchDelay.REAL,
        policy = policy,
        recorder = DispatchRecorder { incidentId, kind, attempt, results ->
            history.get().recordDispatch(incidentId, kind.name, attempt, results)
        },
    )

    @Provides
    fun incidentDispatcherSeam(dispatcher: CompositeEmergencyDispatcher): IncidentDispatcher =
        dispatcher

    @Provides
    @Singleton
    fun emergencyDispatcher(dispatcher: IncidentDispatcher): EmergencyDispatcher = dispatcher
}
