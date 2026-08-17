package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchResult
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.EmergencyDispatcher
import com.checkyoursenior.contract.IncidentSnapshot

interface IncidentDispatcher : EmergencyDispatcher {
    suspend fun send(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
        kind: AlertKind,
    ): List<RecordedDispatch>

    override suspend fun dispatch(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
    ): List<DispatchResult> = send(incident, targets, AlertKind.ALERT).map { it.result }
}

data class RecordedDispatch(val result: DispatchResult, val reason: DispatchReason)
