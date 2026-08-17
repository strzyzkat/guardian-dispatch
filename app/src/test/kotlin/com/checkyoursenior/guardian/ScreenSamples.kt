package com.checkyoursenior.guardian

import androidx.compose.runtime.Composable
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownUiState
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.feature.contacts.ContactsScreen
import com.checkyoursenior.guardian.feature.countdown.CountdownScreen
import com.checkyoursenior.guardian.feature.countdown.FalseAlarmQuestionScreen
import com.checkyoursenior.guardian.feature.diagnostics.DiagnosticsScreen
import com.checkyoursenior.guardian.feature.home.ContactsKnowledge
import com.checkyoursenior.guardian.feature.home.HomeScreen
import com.checkyoursenior.guardian.feature.home.HomeState
import com.checkyoursenior.guardian.feature.incidents.IncidentDetailScreen
import com.checkyoursenior.guardian.feature.incidents.IncidentHistoryScreen
import com.checkyoursenior.guardian.feature.onboarding.ContactStepNotice
import com.checkyoursenior.guardian.feature.onboarding.HowItWorksScreen
import com.checkyoursenior.guardian.feature.onboarding.OnboardingContactsScreen
import com.checkyoursenior.guardian.feature.onboarding.PermissionScreen
import com.checkyoursenior.guardian.feature.onboarding.SelfTestScreen
import com.checkyoursenior.guardian.feature.onboarding.SensitivityScreen
import com.checkyoursenior.guardian.feature.onboarding.WelcomeScreen
import com.checkyoursenior.guardian.feature.settings.SettingsScreen
import com.checkyoursenior.guardian.feature.settings.SettingsState
import com.checkyoursenior.guardian.feature.settings.VolumeStep
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.incident.FallFact
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.power.OemBatteryKiller
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.AppLanguage
import com.checkyoursenior.guardian.service.ComponentFailure
import com.checkyoursenior.guardian.service.DiagnosticsSnapshot
import com.checkyoursenior.guardian.service.DispatchAttemptSummary
import com.checkyoursenior.guardian.service.IncidentDetail
import com.checkyoursenior.guardian.service.IncidentHistoryPage
import com.checkyoursenior.guardian.service.IncidentSummary
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState
import com.checkyoursenior.guardian.service.PowerSnapshot
import com.checkyoursenior.guardian.service.RefusedFallSummary
import com.checkyoursenior.guardian.service.RejectionSummary
import com.checkyoursenior.guardian.service.SensingHealth
import com.checkyoursenior.guardian.service.SensitivityStatus
import com.checkyoursenior.guardian.service.SensorHealth

object ScreenSamples {
    val all: List<ScreenSample> = listOf(
        ScreenSample("onboarding-welcome") { WelcomeScreen(onNext = {}) },
        ScreenSample("onboarding-how") { HowItWorksScreen(onNext = {}, onBack = {}) },
        ScreenSample("onboarding-permissions") {
            PermissionScreen(
                step = PermissionStep.BACKGROUND_LOCATION,
                stepNumber = 3,
                stepCount = 7,
                onAllow = {},
                onSkip = {},
            )
        },
        ScreenSample("onboarding-battery") {
            PermissionScreen(
                step = PermissionStep.BATTERY_OPTIMISATION,
                stepNumber = 6,
                stepCount = 7,
                onAllow = {},
                onSkip = {},
                oemGuidance = OemBatteryKiller.XIAOMI,
            )
        },
        ScreenSample("onboarding-contacts") {
            OnboardingContactsScreen(
                contacts = listOf(TARGET),
                notice = ContactStepNotice.NONE,
                onAdd = {},
                onRemove = {},
                onPickFromPhone = {},
                onNext = {},
                onBack = {},
            )
        },
        ScreenSample("onboarding-contacts-read-failed") {
            OnboardingContactsScreen(
                contacts = emptyList(),
                notice = ContactStepNotice.READ_FAILED,
                onAdd = {},
                onRemove = {},
                onPickFromPhone = {},
                onNext = {},
                onBack = {},
            )
        },
        ScreenSample("onboarding-sensitivity") {
            SensitivityScreen(
                selected = SensitivityProfile.BALANCED,
                onSelect = {},
                onNext = {},
                onBack = {},
            )
        },
        ScreenSample("onboarding-selftest") {
            SelfTestScreen(
                selfTest = { SelfTestOutcome.Completed("Ala, this is a test from Guardian. Nobody was alerted.") },
                onNext = {},
                onBack = {},
            )
        },
        ScreenSample("home") {
            HomeScreen(
                state = HomeState.from(
                    MonitorUiState(MonitorStatus.MONITORING),
                    gaps = emptyList(),
                    lastSelfTestAtEpochMillis = WHEN_TESTED,
                    batteryDrainPercentPerHour = 1.4,
                ),
                selfTestBlocker = null,
                onTestAlarm = {},
                onResume = {},
                onFinishSetup = {},
                onManageContacts = {},
                onHistory = {},
                onSettings = {},
            )
        },
        ScreenSample("home-contacts-unreadable") {
            HomeScreen(
                state = HomeState.from(
                    MonitorUiState(MonitorStatus.MONITORING),
                    gaps = emptyList(),
                    lastSelfTestAtEpochMillis = WHEN_TESTED,
                    batteryDrainPercentPerHour = 1.4,
                    contacts = ContactsKnowledge.UNREADABLE,
                ),
                selfTestBlocker = null,
                onTestAlarm = {},
                onResume = {},
                onFinishSetup = {},
                onManageContacts = {},
                onHistory = {},
                onSettings = {},
            )
        },
        ScreenSample("contacts") {
            ContactsScreen(
                contacts = listOf(SavedContact(TARGET, verifiedAtEpochMillis = WHEN_TESTED)),
                notice = null,
                writeFailed = false,
                readFailed = false,
                staleContact = null,
                onSave = { _, _ -> },
                onRemove = {},
                onMove = { _, _ -> },
                onVerify = {},
                onDone = {},
            )
        },
        ScreenSample("contacts-write-failed") {
            ContactsScreen(
                contacts = listOf(SavedContact(TARGET, verifiedAtEpochMillis = WHEN_TESTED)),
                notice = null,
                writeFailed = true,
                readFailed = false,
                staleContact = null,
                onSave = { _, _ -> },
                onRemove = {},
                onMove = { _, _ -> },
                onVerify = {},
                onDone = {},
            )
        },
        ScreenSample("contacts-read-failed") {
            ContactsScreen(
                contacts = emptyList(),
                notice = null,
                writeFailed = false,
                readFailed = true,
                staleContact = null,
                onSave = { _, _ -> },
                onRemove = {},
                onMove = { _, _ -> },
                onVerify = {},
                onDone = {},
            )
        },
        ScreenSample("settings") {
            SettingsScreen(
                state = SettingsState(
                    sensitivity = SensitivityProfile.BALANCED,
                    countdownSeconds = AlarmSettings.DEFAULT_COUNTDOWN_SECONDS,
                    volume = VolumeStep.LOUD,
                    language = AppLanguage.SYSTEM,
                    languageChoosable = true,
                    dormancyEnabled = true,
                    wipe = null,
                ),
                onSensitivity = {},
                onCountdownSeconds = {},
                onVolume = {},
                onLanguage = {},
                onDormancy = {},
                onDeleteEverything = {},
                onDiagnostics = {},
                onDone = {},
            )
        },
        ScreenSample("incidents") {
            IncidentHistoryScreen(
                history = IncidentHistoryPage(listOf(SUMMARY, SUMMARY_CANCELLED)),
                unopenable = null,
                onOpen = {},
                onDone = {},
            )
        },
        ScreenSample("incidents-unavailable") {
            IncidentHistoryScreen(
                history = IncidentHistoryPage.Unavailable,
                unopenable = null,
                onOpen = {},
                onDone = {},
            )
        },
        ScreenSample("incidents-partly-unreadable") {
            IncidentHistoryScreen(
                history = IncidentHistoryPage(listOf(SUMMARY), unreadableRows = 2),
                unopenable = null,
                onOpen = {},
                onDone = {},
            )
        },
        ScreenSample("incident-detail-attempts-unavailable") {
            IncidentDetailScreen(
                detail = IncidentDetail(
                    summary = SUMMARY,
                    impactEpochMillis = WHEN_TESTED,
                    batteryPercent = 64,
                    story = emptyList(),
                    location = null,
                    attempts = emptyList(),
                    tracePath = null,
                    attemptsUnavailable = true,
                ),
                onShowOnMap = {},
                onExport = {},
                onBack = {},
            )
        },
        ScreenSample("incident-detail") {
            IncidentDetailScreen(
                detail = IncidentDetail(
                    summary = SUMMARY,
                    impactEpochMillis = WHEN_TESTED,
                    batteryPercent = 64,
                    story = FallFactKind.entries.map { FallFact(it, if (it.decimals == null) null else 1.12f) },
                    location = null,
                    attempts = listOf(DispatchAttemptSummary("Ala", true, DispatchReason.SENT, 1, WHEN_TESTED)),
                    tracePath = null,
                ),
                onShowOnMap = {},
                onExport = {},
                onBack = {},
            )
        },
        ScreenSample("diagnostics") { DiagnosticsScreen(snapshot = DIAGNOSTICS, onDone = {}) },
        ScreenSample("diagnostics-clamped") { DiagnosticsScreen(snapshot = DIAGNOSTICS_CLAMPED, onDone = {}) },
        ScreenSample("countdown-answer") {
            FalseAlarmQuestionScreen(onFalseAlarm = {}, onRealFall = {})
        },
        ScreenSample("countdown", scrollable = false) {
            CountdownScreen(
                state = CountdownUiState(
                    phase = CountdownPhase.COUNTING,
                    incidentId = "incident-1",
                    remainingSeconds = 24,
                    totalSeconds = 30,
                ),
                onCancel = {},
                onDispatchNow = {},
            )
        },
    )

    const val WHEN_TESTED = 1_753_705_920_000L

    val TARGET = DispatchTarget("contact-ala", "Ala", DispatchChannel.SMS, "+48111222333")

    val SUMMARY = IncidentSummary(
        incidentId = "incident-1",
        outcome = IncidentOutcome.DISPATCHED,
        detectedAtEpochMillis = WHEN_TESTED,
        hadLocation = true,
    )

    val SUMMARY_CANCELLED = SUMMARY.copy(incidentId = "incident-2", outcome = IncidentOutcome.CANCELLED)

    val DIAGNOSTICS = DiagnosticsSnapshot(
        running = true,
        engineState = null,
        sensitivity = SensitivityStatus(
            chosen = SensitivityProfile.BALANCED,
            effective = SensitivityProfile.BALANCED,
        ),
        sensors = listOf(
            SensorHealth(SensorChannel.ACCELEROMETER, present = true, achievedRateHz = 205f, maxRangeHz = 400f),
            SensorHealth(SensorChannel.GYROSCOPE, present = true, achievedRateHz = Float.NaN, maxRangeHz = 200f),
            SensorHealth(
                channel = SensorChannel.PRESSURE,
                present = false,
                achievedRateHz = Float.NaN,
                maxRangeHz = Float.NaN,
            ),
        ),
        diagnostic = "ACCELEROMETER: 14 % of the last 4000 samples arrived out of order, limit 10 %",
        sensing = SensingHealth(
            samplesDelivered = 12_345_690L,
            batchingEnabled = false,
            outOfOrderCount = 41L,
            clockResyncCount = 1L,
            clockOffsetNanos = 8_000_000L,
            lastEscalationLatencyNanos = -1L,
            p95EscalationLatencyNanos = -1L,
            escalationsObserved = 0L,
            escalationsNotObserved = 3L,
        ),
        power = PowerSnapshot(
            tierNanos = SamplingTier.entries.associateWith { 3_600_000_000_000L },
            windowDays = 7,
            samplesProcessed = 12_345_678L,
            droppedSamples = 12L,
            batchDeliveries = null,
            schedulerFirings = 40L,
            minBatchSize = 8,
            maxBatchSize = 64,
            meanBatchSize = 12.4f,
            batteryDrainPercentPerHour = 1.4,
            batterySampleCount = 4,
        ),
        refusedFalls = listOf(
            RefusedFallSummary(
                incidentId = "fall-2",
                liveIncidentId = "fall-1",
                reason = RefusalReason.COUNTDOWN_LIVE,
                hasVerdict = true,
            ),
            RefusedFallSummary(
                incidentId = "fall-3",
                liveIncidentId = "fall-1",
                reason = RefusalReason.INCIDENT_OPEN,
                hasVerdict = false,
            ),
        ),
        rejections = listOf(
            RejectionSummary(
                rejectedAtEpochMillis = WHEN_TESTED,
                reason = null,
                explanation = "DROP  conf=0.44 drop=0.81 | ff 0.08g/455ms | imp 31.5g w=4ms",
                fallConfidence = 0.44f,
                dropConfidence = 0.81f,
                hasTrace = true,
            ),
        ),
        componentsReporting = 10,
        failures = listOf(
            ComponentFailure("the vibration", "IllegalStateException: this device has no vibrator"),
        ),
    )

    val DIAGNOSTICS_CLAMPED = DIAGNOSTICS.copy(
        sensitivity = SensitivityStatus(
            chosen = SensitivityProfile.FRAIL,
            effective = SensitivityProfile.BALANCED,
        ),
        sensors = DIAGNOSTICS.sensors.map { sensor ->
            if (sensor.channel == SensorChannel.GYROSCOPE) {
                sensor.copy(present = false, achievedRateHz = Float.NaN, maxRangeHz = Float.NaN)
            } else {
                sensor
            }
        },
        rejections = emptyList(),
    )
}

class ScreenSample(
    val name: String,
    val scrollable: Boolean = true,
    val content: @Composable () -> Unit,
) {
    override fun toString(): String = name
}
