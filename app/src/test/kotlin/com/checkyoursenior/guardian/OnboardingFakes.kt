package com.checkyoursenior.guardian

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.ContactVerification
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.service.SensitivitySettings
import com.checkyoursenior.guardian.service.SetupStore

internal class RecordingSetupStore(
    override var onboarded: Boolean = false,
    override var gaps: List<SetupGap> = emptyList(),
    override var lastSelfTestAtEpochMillis: Long? = null,
    var writable: Boolean = true,
) : SetupStore {
    override fun setOnboarded(value: Boolean): Boolean {
        onboarded = value
        return writable
    }

    override fun setGaps(value: List<SetupGap>): Boolean {
        gaps = value
        return writable
    }

    override fun setLastSelfTestAtEpochMillis(value: Long?): Boolean {
        lastSelfTestAtEpochMillis = value
        return writable
    }
}

internal class RecordingSensitivitySettings(
    override var profile: SensitivityProfile = SensitivityProfile.BALANCED,
    var writable: Boolean = true,
) : SensitivitySettings {
    override fun setProfile(value: SensitivityProfile): Boolean {
        profile = value
        return writable
    }
}

internal class RecordingContactStore : ContactStore {
    val rows = mutableListOf<DispatchTarget>()

    val verified = mutableMapOf<String, Long>()

    var failsToOpen = false

    var reads = 0
        private set

    override suspend fun contacts(): List<SavedContact> {
        reads++
        failIfUnopenable()
        return rows.map { SavedContact(it, verified[it.id]) }
    }

    override suspend fun markVerified(contactId: String, atEpochMillis: Long): Boolean {
        failIfUnwritable()
        if (rows.none { it.id == contactId }) return false
        verified[contactId] = atEpochMillis
        return true
    }

    override suspend fun add(target: DispatchTarget) {
        failIfUnwritable()
        rows.removeAll { it.id == target.id }
        rows += target
    }

    override suspend fun remove(contactId: String): Boolean {
        failIfUnwritable()
        return rows.removeAll { it.id == contactId }
    }

    override suspend fun reorder(contactIds: List<String>) {
        failIfUnwritable()
        val named = contactIds.mapNotNull { id -> rows.firstOrNull { it.id == id } }
        val rest = rows.filterNot { it.id in contactIds }
        rows.clear()
        rows += named + rest
    }

    var failsToWrite = false

    private fun failIfUnopenable() =
        check(!failsToOpen) { "the device cannot produce the key this database is encrypted with" }

    private fun failIfUnwritable() {
        failIfUnopenable()
        check(!failsToWrite) { "there is no room on this device to write" }
    }
}

internal class RecordingContactVerification : ContactVerification {
    val sent = mutableListOf<String>()

    var outcome = VerificationOutcome.SENT

    override suspend fun sendTestMessage(contact: SavedContact): VerificationOutcome {
        sent += contact.target.id
        return outcome
    }
}
