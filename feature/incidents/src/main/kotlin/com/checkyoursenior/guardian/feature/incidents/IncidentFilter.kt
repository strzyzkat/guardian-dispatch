package com.checkyoursenior.guardian.feature.incidents

import com.checkyoursenior.guardian.model.incident.IncidentOutcome

enum class IncidentFilter(val outcome: IncidentOutcome?) {
    ALL(outcome = null),

    TOLD(IncidentOutcome.DISPATCHED),

    SAID_ALL_RIGHT(IncidentOutcome.CANCELLED),

    FALSE_ALARM(IncidentOutcome.RETRACTED),

    REFUSED(IncidentOutcome.REFUSED),
    ;

    fun matches(candidate: IncidentOutcome): Boolean = outcome == null || outcome == candidate
}
