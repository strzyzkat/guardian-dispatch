package com.checkyoursenior.guardian.service

import android.util.Log
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.emergency.dispatch.SmsAvailability
import com.checkyoursenior.guardian.emergency.dispatch.SmsSendResult
import com.checkyoursenior.guardian.emergency.dispatch.SmsSender
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.ContactVerification
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import kotlin.coroutines.cancellation.CancellationException

class GuardianContactVerification(
    private val sender: SmsSender,
    private val contacts: ContactStore,
    private val wallClock: WallClock,
    private val message: () -> String,
) : ContactVerification {
    override suspend fun sendTestMessage(contact: SavedContact): VerificationOutcome {
        when (sender.availability()) {
            SmsAvailability.PERMISSION_DENIED -> return VerificationOutcome.NO_PERMISSION
            SmsAvailability.NO_TELEPHONY -> return VerificationOutcome.NO_TELEPHONY
            SmsAvailability.AVAILABLE -> Unit
        }

        return when (sender.send(contact.target.address, message())) {
            is SmsSendResult.Sent -> {
                runCatching { contacts.markVerified(contact.target.id, wallClock.nowMillis()) }
                    .onFailure {
                        if (it is CancellationException) throw it
                        Log.w(TAG, "${contact.target.id} was texted; the verification was not stored", it)
                    }
                VerificationOutcome.SENT
            }

            is SmsSendResult.Failed -> VerificationOutcome.FAILED
        }
    }

    private companion object {
        const val TAG = "GuardianContacts"
    }
}
