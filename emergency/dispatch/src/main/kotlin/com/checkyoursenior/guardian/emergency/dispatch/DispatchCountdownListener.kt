package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal
import kotlinx.coroutines.CoroutineScope

@Suppress("LongParameterList")
class DispatchCountdownListener(
    private val dispatcher: IncidentDispatcher,
    private val contacts: ContactBook,
    private val snapshots: IncidentSnapshotSource,
    scope: CoroutineScope,
    private val wakeLock: AlertWakeLock = AlertWakeLock.None,
    private val policy: DispatchPolicy = DispatchPolicy(),
    private val onLocationSent: (incidentId: String, fix: GeoFix?) -> Unit = { _, _ -> },
    private val localAlarm: DispatchTarget = DispatchTargets.LOCAL_ALARM,
    private val outcomes: AlertOutcomeReporter = AlertOutcomeReporter.None,
) : CountdownListener, DiagnosedComponent {
    @Volatile
    var lastResults: List<RecordedDispatch> = emptyList()
        private set

    @Volatile
    var lastFailure: String? = null
        private set

    override val diagnosticName: String = "the alert being sent"

    override val diagnosticFailure: String?
        get() = lastFailure

    override fun onStarted(incidentId: String, remainingNanos: Long) = Unit

    override fun onTick(incidentId: String, remainingNanos: Long) = Unit

    override fun onCancelled(incidentId: String): Unit = TODO()

    override fun onExpired(incidentId: String): Unit = TODO()

    override fun onRetracted(incidentId: String): Unit = TODO()

    override fun onClosed(incidentId: String): Unit = TODO()

    override fun onRefused(refusal: Refusal) = Unit

    fun onLocationImproved(incidentId: String): Unit = TODO()
}