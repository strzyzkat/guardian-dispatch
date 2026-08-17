package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot

enum class AlertKind {
    ALERT,

    LOCATION_UPDATE,

    RETRACTION,
    ;

    val carriesLocation: Boolean get() = this == ALERT || this == LOCATION_UPDATE
}

fun interface AlertMessageFactory {
    fun messageFor(incident: IncidentSnapshot, target: DispatchTarget, kind: AlertKind): String
}
