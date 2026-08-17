package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.model.onboarding.SetupGap

interface SetupStore {
    val onboarded: Boolean

    fun setOnboarded(value: Boolean): Boolean

    val gaps: List<SetupGap>

    fun setGaps(value: List<SetupGap>): Boolean

    val lastSelfTestAtEpochMillis: Long?

    fun setLastSelfTestAtEpochMillis(value: Long?): Boolean
}

class SharedPreferencesSetupStore(context: Context) : SetupStore {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override val onboarded: Boolean
        get() = preferences.getBoolean(KEY_ONBOARDED, false)

    override fun setOnboarded(value: Boolean): Boolean =
        preferences.commitChecked { putBoolean(KEY_ONBOARDED, value) }

    override val gaps: List<SetupGap>
        get() {
            val stored = preferences.getStringSet(KEY_GAPS, emptySet()).orEmpty()
            return SetupGap.entries.filter { it.name in stored }
        }

    override fun setGaps(value: List<SetupGap>): Boolean =
        preferences.commitChecked { putStringSet(KEY_GAPS, value.mapTo(mutableSetOf()) { it.name }) }

    override val lastSelfTestAtEpochMillis: Long?
        get() = preferences.getLong(KEY_LAST_SELF_TEST, NEVER).takeIf { it != NEVER }

    override fun setLastSelfTestAtEpochMillis(value: Long?): Boolean =
        preferences.commitChecked { putLong(KEY_LAST_SELF_TEST, value ?: NEVER) }

    private companion object {
        const val FILE_NAME = "guardian-monitor"
        const val KEY_ONBOARDED = "onboarding-complete"
        const val KEY_GAPS = "setup-gaps"
        const val KEY_LAST_SELF_TEST = "last-self-test-epoch-millis"

        const val NEVER = -1L
    }
}
