package com.checkyoursenior.guardian.emergency.dispatch

internal fun delivered(detail: String) = DispatchOutcome.Delivered(detail, DispatchReason.SENT)

internal fun retryable(detail: String) = DispatchOutcome.Retryable(detail, DispatchReason.SEND_FAILED)

internal fun permanent(detail: String) = DispatchOutcome.Permanent(detail, DispatchReason.SEND_FAILED)

internal fun unavailable(detail: String) = DispatchOutcome.Unavailable(detail, DispatchReason.NO_TELEPHONY)
