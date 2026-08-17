package com.checkyoursenior.guardian

import android.app.Application
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporter
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporterOwner
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer
import com.checkyoursenior.guardian.service.DataRetention
import com.checkyoursenior.guardian.service.DataRetentionOwner
import com.checkyoursenior.guardian.service.IncidentCollectors
import com.checkyoursenior.guardian.service.IncidentResumption
import com.checkyoursenior.guardian.service.MonitorController
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorNotifications
import com.checkyoursenior.guardian.service.RetentionSchedule
import com.checkyoursenior.guardian.service.ServiceDiagnostics
import com.checkyoursenior.guardian.service.ServiceDiagnosticsOwner
import com.checkyoursenior.guardian.service.UnresolvedIncidentOwner
import com.checkyoursenior.guardian.service.UnresolvedIncidentResumer
import com.checkyoursenior.guardian.service.VitalsAvailabilityCache
import com.checkyoursenior.guardian.service.VitalsAvailabilityOwner
import com.checkyoursenior.guardian.service.Watchdog
import com.checkyoursenior.guardian.service.WatchdogOwner
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GuardianApplication :
    Application(),
    MonitorControllerOwner,
    WatchdogOwner,
    CountdownSessionOwner,
    FalseAlarmReporterOwner,
    ServiceDiagnosticsOwner,
    UnresolvedIncidentOwner,
    VitalsAvailabilityOwner,
    DataRetentionOwner {
    @Inject
    lateinit var injectedMonitorController: MonitorController

    @Inject
    lateinit var injectedWatchdog: Watchdog

    @Inject
    lateinit var injectedDataRetention: DataRetention

    @Inject
    lateinit var injectedRetentionSchedule: RetentionSchedule

    @Inject
    lateinit var injectedCountdownSession: CountdownSession

    @Inject
    lateinit var injectedUnresolvedIncidents: UnresolvedIncidentResumer

    @Inject
    lateinit var injectedVitalsAvailability: VitalsAvailabilityCache

    @Inject
    lateinit var injectedIncidentCollectors: IncidentCollectors

    @Inject
    lateinit var injectedServiceDiagnostics: ServiceDiagnostics

    @Inject
    lateinit var injectedMonitorNotifications: MonitorNotifications

    override val monitorController: MonitorController get() = injectedMonitorController

    override val watchdog: Watchdog get() = injectedWatchdog

    override val countdownSession: CountdownSession get() = injectedCountdownSession

    override val unresolvedIncidents: IncidentResumption get() = injectedUnresolvedIncidents

    override val vitalsAvailability: VitalsAvailabilityCache get() = injectedVitalsAvailability

    override val dataRetention: DataRetention get() = injectedDataRetention

    override val serviceDiagnostics: ServiceDiagnostics get() = injectedServiceDiagnostics

    override val monitorNotifications: MonitorNotifications get() = injectedMonitorNotifications

    override val falseAlarmReporter: FalseAlarmReporter = object : FalseAlarmReporter {
        override fun onFalseAlarm(incidentId: String) =
            injectedIncidentCollectors.onFalseAlarmAnswer(incidentId, FalseAlarmAnswer.FALSE_ALARM)

        override fun onRealFall(incidentId: String) =
            injectedIncidentCollectors.onFalseAlarmAnswer(incidentId, FalseAlarmAnswer.REAL_FALL)
    }

    override fun onCreate() {
        super.onCreate()
        injectedRetentionSchedule.enqueueDailySweep()
    }
}
