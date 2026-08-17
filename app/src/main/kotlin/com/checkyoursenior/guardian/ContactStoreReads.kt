package com.checkyoursenior.guardian

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.SavedContact
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

internal suspend fun ContactStore.savedOrEmpty(): List<SavedContact> = readSaved().contacts

internal data class ContactRead(val contacts: List<SavedContact>, val readFailed: Boolean)

internal suspend fun ContactStore.readSaved(): ContactRead =
    runCatching {
        withTimeoutOrNull(READ_TIMEOUT_MILLIS) { ContactRead(contacts(), readFailed = false) }
            ?: ContactRead(emptyList(), readFailed = true)
    }
        .onFailure { if (it is CancellationException) throw it }
        .getOrDefault(ContactRead(emptyList(), readFailed = true))

internal suspend fun ContactStore.contactsOrEmpty(): List<DispatchTarget> =
    savedOrEmpty().map { it.target }

internal const val READ_TIMEOUT_MILLIS = 5_000L
