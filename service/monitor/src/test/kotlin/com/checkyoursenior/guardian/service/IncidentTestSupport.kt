package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.data.health.VitalsRepository
import com.checkyoursenior.guardian.data.location.DiagnosedLocationProvider
import com.checkyoursenior.guardian.data.location.LocationAvailability
import com.checkyoursenior.guardian.emergency.dispatch.AlertKind
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.emergency.dispatch.IncidentDispatcher
import com.checkyoursenior.guardian.emergency.dispatch.RecordedDispatch
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.UnresolvedIncident
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer

internal class RecordingIncidentDispatcher : IncidentDispatcher {
    data class Sent(val incident: IncidentSnapshot, val targets: List<DispatchTarget>, val kind: AlertKind)

    val sends: MutableList<Sent> = mutableListOf()

    val kinds: List<AlertKind> get() = sends.map { it.kind }

    val toContacts: List<Sent>
        get() = sends.filterNot { it.targets.singleOrNull()?.channel == DispatchChannel.LOCAL_ALARM }

    val contactKinds: List<AlertKind> get() = toContacts.map { it.kind }

    var onSend: (() -> Unit)? = null

    var succeeds: Boolean = true

    override suspend fun send(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
        kind: AlertKind,
    ): List<RecordedDispatch> {
        sends += Sent(incident, targets, kind)
        onSend?.invoke()
        return targets.map {
            val reached = succeeds || it.channel == DispatchChannel.LOCAL_ALARM
            RecordedDispatch(
                result = DispatchResult(it, success = reached, detail = "recorded", attemptedAtEpochMillis = 0L),
                reason = if (reached) DispatchReason.SENT else DispatchReason.SEND_FAILED,
            )
        }
    }
}

internal class ScriptedLocationProvider(
    var availability: LocationAvailability = LocationAvailability.AVAILABLE,
    var cached: GeoFix? = null,
    var coarseOnly: Boolean = false,
) : DiagnosedLocationProvider {
    override fun coarseOnly(): Boolean = coarseOnly

    override val diagnosticName: String = "ScriptedLocationProvider"

    override val diagnosticFailure: String? = null

    private var listener: ((GeoFix) -> Unit)? = null

    var subscribed: Boolean = false
        private set

    override fun availability(): LocationAvailability = availability

    override fun requestLastKnown(onResult: (GeoFix?) -> Unit) = onResult(cached)

    override fun requestUpdates(onFix: (GeoFix) -> Unit): Cancellable {
        listener = onFix
        subscribed = true
        return Cancellable {
            listener = null
            subscribed = false
        }
    }

    fun publish(fix: GeoFix) {
        listener?.invoke(fix)
    }
}

internal class ScriptedVitalsRepository(
    var availability: VitalsAvailability = VitalsAvailability.AVAILABLE,
    var snapshot: VitalsSnapshot = VitalsSnapshot(heartRateBpmAfter = 126, available = true),
) : VitalsRepository {
    val readsAt: MutableList<Long> = mutableListOf()

    override suspend fun availability(): VitalsAvailability = availability

    override suspend fun read(impactEpochMillis: Long): VitalsSnapshot {
        readsAt += impactEpochMillis
        return snapshot
    }
}

internal class RecordingUnresolvedIncidentStore(
    private var stored: UnresolvedIncident? = null,
) : UnresolvedIncidentStore {
    val log: MutableList<String> = mutableListOf()

    val saved: List<UnresolvedIncident> get() = saves.toList()

    private val saves = mutableListOf<UnresolvedIncident>()

    var writesSucceed: Boolean = true

    override fun load(): UnresolvedIncident? = stored

    override fun save(incident: UnresolvedIncident): Boolean {
        log += "save:${incident.incidentId}@${incident.startedAtEpochMillis}"
        if (!writesSucceed) return false
        stored = incident
        saves += incident
        return true
    }

    override fun clear(): Boolean {
        log += "clear"
        if (!writesSucceed) return false
        stored = null
        return true
    }
}

internal class RecordingIncidentHistory : IncidentHistory {
    val outcomes: MutableList<Pair<String, IncidentOutcome>> = mutableListOf()

    val rejections: MutableList<FallVerdict> = mutableListOf()

    data class SuppressedDrop(
        val verdict: FallVerdict,
        val rejectedAtEpochMillis: Long,
        val tracePath: String?,
    )

    val suppressedDrops: MutableList<SuppressedDrop> = mutableListOf()

    val attachedTraces: MutableList<Pair<String, String?>> = mutableListOf()

    val refusals: MutableList<IncidentSnapshot> = mutableListOf()

    val refusalContexts: MutableList<Pair<String, String>> = mutableListOf()

    data class Dispatch(
        val incidentId: String,
        val alertKind: String,
        val attemptNumber: Int,
        val results: List<RecordedDispatch>,
    )

    val dispatches: MutableList<Dispatch> = mutableListOf()

    override fun record(incidentId: String, outcome: IncidentOutcome) {
        outcomes += incidentId to outcome
    }

    override fun recordRejection(verdict: FallVerdict) {
        rejections += verdict
    }

    override fun recordSuppressedDrop(verdict: FallVerdict, rejectedAtEpochMillis: Long, tracePath: String?) {
        suppressedDrops += SuppressedDrop(verdict, rejectedAtEpochMillis, tracePath)
    }

    override fun attachTrace(incidentId: String, tracePath: String?) {
        attachedTraces += incidentId to tracePath
    }

    override fun recordRefusal(snapshot: IncidentSnapshot, liveIncidentId: String, refusalReason: String) {
        refusals += snapshot
        refusalContexts += liveIncidentId to refusalReason
    }

    override fun recordDispatch(
        incidentId: String,
        alertKind: String,
        attemptNumber: Int,
        results: List<RecordedDispatch>,
    ) {
        dispatches += Dispatch(incidentId, alertKind, attemptNumber, results)
    }
}

internal class RecordingIncidentTraces : IncidentTraces {
    data class Confirmed(val incidentId: String, val verdict: FallVerdict, val capture: TraceCapture)

    val confirmed: MutableList<Confirmed> = mutableListOf()

    val drops: MutableList<Confirmed> = mutableListOf()

    val outcomes: MutableList<Pair<String, IncidentOutcome>> = mutableListOf()

    val outcomeAnswers: MutableList<Pair<String, FalseAlarmAnswer>> = mutableListOf()

    val lateAnswers: MutableList<Pair<String, FalseAlarmAnswer>> = mutableListOf()

    val closed: MutableList<String> = mutableListOf()

    override fun onFallConfirmed(incidentId: String, verdict: FallVerdict, capture: TraceCapture) {
        confirmed += Confirmed(incidentId, verdict, capture)
    }

    override fun onSuppressedDrop(incidentId: String, verdict: FallVerdict, capture: TraceCapture) {
        drops += Confirmed(incidentId, verdict, capture)
    }

    override fun onOutcome(incidentId: String, outcome: IncidentOutcome, answer: FalseAlarmAnswer) {
        outcomes += incidentId to outcome
        outcomeAnswers += incidentId to answer
    }

    override fun onFalseAlarmAnswer(incidentId: String, answer: FalseAlarmAnswer) {
        lateAnswers += incidentId to answer
    }

    override fun onClosed(incidentId: String) {
        closed += incidentId
    }
}

internal class FixedBatteryLevelReader(
    override val capacityPercent: Int = 61,
    override val isCharging: Boolean = false,
) : BatteryLevelReader

internal class FixedDeviceProfile(override val deviceProfileId: String = "test-device") : DeviceProfileSource

internal fun contact(id: String = "ala", priority: Int = 0): DispatchTarget = DispatchTarget(
    id = id,
    displayName = id.replaceFirstChar { it.uppercase() },
    channel = DispatchChannel.SMS,
    address = "+15550101",
    priority = priority,
)

internal fun geoFix(
    accuracyMetres: Float = 12.4f,
    epochMillis: Long = 1_753_705_920_000L,
    isStale: Boolean = false,
): GeoFix = GeoFix(
    latitude = 52.2297,
    longitude = 21.0122,
    accuracyMetres = accuracyMetres,
    epochMillis = epochMillis,
    provider = "scripted",
    isStale = isStale,
)
