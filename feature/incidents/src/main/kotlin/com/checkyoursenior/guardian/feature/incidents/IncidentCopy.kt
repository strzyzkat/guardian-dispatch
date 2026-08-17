package com.checkyoursenior.guardian.feature.incidents

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.model.incident.FallFact
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import java.util.Locale

@StringRes
internal fun sentenceFor(reason: DispatchReason): Int = when (reason) {
    DispatchReason.UNKNOWN -> R.string.incidents_reason_unknown
    DispatchReason.SENT -> R.string.incidents_reason_sent
    DispatchReason.NOTIFICATION_POSTED -> R.string.incidents_reason_notification_posted
    DispatchReason.ALARM_STARTED -> R.string.incidents_reason_alarm_started
    DispatchReason.ALARM_ALREADY_SOUNDING -> R.string.incidents_reason_alarm_already_sounding
    DispatchReason.REFUSED_PHONE_CALL -> R.string.incidents_reason_refused_phone_call
    DispatchReason.RATE_LIMITED -> R.string.incidents_reason_rate_limited
    DispatchReason.CHANNEL_NOT_IN_BUILD -> R.string.incidents_reason_channel_not_in_build
    DispatchReason.SMS_PERMISSION_DENIED -> R.string.incidents_reason_sms_permission_denied
    DispatchReason.NO_TELEPHONY -> R.string.incidents_reason_no_telephony
    DispatchReason.NO_NUMBER_SAVED -> R.string.incidents_reason_no_number_saved
    DispatchReason.SEND_FAILED -> R.string.incidents_reason_send_failed
    DispatchReason.CHANNEL_THREW -> R.string.incidents_reason_channel_threw
    DispatchReason.CHANNEL_TIMED_OUT -> R.string.incidents_reason_channel_timed_out
}

@Composable
internal fun sentence(fact: FallFact): String {
    val resource = sentenceFor(fact.kind)
    val decimals = fact.kind.decimals
    if (fact.value == null || decimals == null) return stringResource(resource)
    return stringResource(resource, String.format(Locale.getDefault(), "%.${decimals}f", fact.value))
}

@StringRes
internal fun sentenceFor(kind: FallFactKind): Int = when (kind) {
    FallFactKind.WALKING_BEFORE -> R.string.incidents_fact_walking_before
    FallFactKind.FELL_FREELY -> R.string.incidents_fact_fell_freely
    FallFactKind.FELL_A_DISTANCE -> R.string.incidents_fact_fell_a_distance
    FallFactKind.LANDED_HARD -> R.string.incidents_fact_landed_hard
    FallFactKind.POSITION_CHANGED -> R.string.incidents_fact_position_changed
    FallFactKind.STAYED_STILL -> R.string.incidents_fact_stayed_still
    FallFactKind.NOT_A_DROPPED_PHONE -> R.string.incidents_fact_not_a_dropped_phone
}

@StringRes
internal fun chipFor(outcome: IncidentOutcome): Int = when (outcome) {
    IncidentOutcome.COUNTING -> R.string.incidents_outcome_counting
    IncidentOutcome.DISPATCHED -> R.string.incidents_outcome_dispatched
    IncidentOutcome.CANCELLED -> R.string.incidents_outcome_cancelled
    IncidentOutcome.RETRACTED -> R.string.incidents_outcome_retracted
    IncidentOutcome.REFUSED -> R.string.incidents_outcome_refused
}

@StringRes
internal fun labelFor(filter: IncidentFilter): Int = when (filter) {
    IncidentFilter.ALL -> R.string.incidents_filter_all
    IncidentFilter.TOLD -> R.string.incidents_outcome_dispatched
    IncidentFilter.SAID_ALL_RIGHT -> R.string.incidents_outcome_cancelled
    IncidentFilter.FALSE_ALARM -> R.string.incidents_outcome_retracted
    IncidentFilter.REFUSED -> R.string.incidents_outcome_refused
}
