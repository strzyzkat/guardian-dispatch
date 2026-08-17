package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.model.onboarding.SetupGap

class RecordingSetupStore(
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
