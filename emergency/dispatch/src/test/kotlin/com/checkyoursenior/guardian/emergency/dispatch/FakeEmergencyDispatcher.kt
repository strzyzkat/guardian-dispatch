package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot
import kotlinx.coroutines.CompletableDeferred

class FakeEmergencyDispatcher : IncidentDispatcher {
    data class Sent(
        val incident: IncidentSnapshot,
        val targets: List<DispatchTarget>,
        val kind: AlertKind,
    )

    val sends: MutableList<Sent> = mutableListOf()

    val failFor: MutableSet<String> = mutableSetOf()

    val rateLimit: MutableSet<String> = mutableSetOf()

    var throws: Exception? = null

    var holdsUntil: CompletableDeferred<Unit>? = null

    val alert: Sent? get() = sends.firstOrNull { it.kind == AlertKind.ALERT }

    val kinds: List<AlertKind> get() = sends.map { it.kind }

    override suspend fun send(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
        kind: AlertKind,
    ): List<RecordedDispatch> {
        holdsUntil?.await()
        sends += Sent(incident, targets, kind)
        throws?.let { throw it }
        return targets.map { target ->
            val refused = target.id in rateLimit
            val reached = !refused && target.id !in failFor
            RecordedDispatch(
                result = DispatchResult(
                    target = target,
                    success = reached,
                    detail = "fake dispatch of $kind",
                    attemptedAtEpochMillis = FixedWallClock.FIRST_MILLIS,
                ),
                reason = when {
                    refused -> DispatchReason.RATE_LIMITED
                    reached -> DispatchReason.SENT
                    else -> DispatchReason.SEND_FAILED
                },
            )
        }
    }
}
