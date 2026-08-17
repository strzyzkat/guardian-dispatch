package com.checkyoursenior.guardian.model.contacts

import com.checkyoursenior.contract.DispatchTarget

interface ContactStore {
    suspend fun contacts(): List<SavedContact>

    suspend fun add(target: DispatchTarget)

    suspend fun remove(contactId: String): Boolean

    suspend fun reorder(contactIds: List<String>)

    suspend fun markVerified(contactId: String, atEpochMillis: Long): Boolean
}

data class SavedContact(
    val target: DispatchTarget,
    val verifiedAtEpochMillis: Long? = null,
)

fun contactIdFor(number: String): String = "contact-" + number.filter { it.isDigit() }

fun interface ContactVerification {
    suspend fun sendTestMessage(contact: SavedContact): VerificationOutcome
}

enum class VerificationOutcome {
    SENT,

    NO_PERMISSION,

    NO_TELEPHONY,

    FAILED,
}
