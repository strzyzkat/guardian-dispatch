package com.checkyoursenior.guardian.service

import android.content.Context

interface DormancySettings {
    val dormantTierEnabled: Boolean

    fun setDormantTierEnabled(value: Boolean): Boolean
}

class SharedPreferencesDormancySettings(context: Context) : DormancySettings {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override val dormantTierEnabled: Boolean
        get() = preferences.getBoolean(KEY_DORMANT_ENABLED, DEFAULT_ENABLED)

    override fun setDormantTierEnabled(value: Boolean): Boolean =
        preferences.commitChecked { putBoolean(KEY_DORMANT_ENABLED, value) }

    private companion object {
        const val FILE_NAME = "guardian-monitor"
        const val KEY_DORMANT_ENABLED = "dormant-tier-enabled"

        const val DEFAULT_ENABLED = true
    }
}
