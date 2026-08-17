package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot

enum class SmsAvailability {
    AVAILABLE,

    PERMISSION_DENIED,

    NO_TELEPHONY,
}

sealed interface SmsSendResult {
    data class Sent(val segmentCount: Int) : SmsSendResult

    data class Failed(val reason: String, val retryable: Boolean) : SmsSendResult
}

interface SmsSender {
    fun availability(): SmsAvailability

    suspend fun send(address: String, message: String): SmsSendResult
}

class SmsDispatcher(
    private val sender: SmsSender,
    private val messages: AlertMessageFactory,
) : ChannelDispatcher {
    override suspend fun send(
        incident: IncidentSnapshot,
        target: DispatchTarget,
        kind: AlertKind,
    ): DispatchOutcome {
        when (sender.availability()) {
            SmsAvailability.PERMISSION_DENIED ->
                return DispatchOutcome.Unavailable(PERMISSION_DENIED, DispatchReason.SMS_PERMISSION_DENIED)
            SmsAvailability.NO_TELEPHONY ->
                return DispatchOutcome.Unavailable(NO_TELEPHONY, DispatchReason.NO_TELEPHONY)
            SmsAvailability.AVAILABLE -> Unit
        }
        if (target.address.isBlank()) {
            return DispatchOutcome.Permanent(
                "${target.displayName} has no phone number saved",
                DispatchReason.NO_NUMBER_SAVED,
            )
        }

        return when (val result = sender.send(target.address, messages.messageFor(incident, target, kind))) {
            is SmsSendResult.Sent -> DispatchOutcome.Delivered(
                "texted ${target.displayName} in ${result.segmentCount} part(s)",
                DispatchReason.SENT,
            )
            is SmsSendResult.Failed -> {
                val detail = "we couldn't text ${target.displayName} — ${result.reason}"
                if (result.retryable) {
                    DispatchOutcome.Retryable(detail, DispatchReason.SEND_FAILED)
                } else {
                    DispatchOutcome.Permanent(detail, DispatchReason.SEND_FAILED)
                }
            }
        }
    }

    companion object {
        const val PERMISSION_DENIED: String = "permission to send text messages was declined"

        const val NO_TELEPHONY: String = "this device cannot send text messages"
    }
}
