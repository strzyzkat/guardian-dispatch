package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot

sealed interface AlertNotifyResult {
    object Posted : AlertNotifyResult

    data class Failed(val reason: String, val retryable: Boolean) : AlertNotifyResult
}

interface AlertNotifier {
    fun notifyToSend(target: DispatchTarget, message: String): AlertNotifyResult
}

class NotificationDispatcher(
    private val notifier: AlertNotifier,
    private val messages: AlertMessageFactory,
) : ChannelDispatcher {
    override suspend fun send(
        incident: IncidentSnapshot,
        target: DispatchTarget,
        kind: AlertKind,
    ): DispatchOutcome {
        val message = messages.messageFor(incident, target, kind)
        return when (val result = notifier.notifyToSend(target, message)) {
            AlertNotifyResult.Posted -> DispatchOutcome.Delivered(
                "asked you to text ${target.displayName} yourself",
                DispatchReason.NOTIFICATION_POSTED,
            )

            is AlertNotifyResult.Failed -> {
                val detail = "we couldn't ask you to text ${target.displayName} — ${result.reason}"
                if (result.retryable) {
                    DispatchOutcome.Retryable(detail, DispatchReason.SEND_FAILED)
                } else {
                    DispatchOutcome.Permanent(detail, DispatchReason.SEND_FAILED)
                }
            }
        }
    }
}
