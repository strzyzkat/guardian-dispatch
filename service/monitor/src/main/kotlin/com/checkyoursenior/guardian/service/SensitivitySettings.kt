package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.contract.SensitivityProfile

interface SensitivitySettings {
    val profile: SensitivityProfile

    fun setProfile(value: SensitivityProfile): Boolean
}

class SharedPreferencesSensitivitySettings(context: Context) : SensitivitySettings {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override val profile: SensitivityProfile
        get() {
            val stored = preferences.getString(KEY_PROFILE, null)
            return SensitivityProfile.entries.firstOrNull { it.name == stored } ?: DEFAULT
        }

    override fun setProfile(value: SensitivityProfile): Boolean =
        preferences.commitChecked { putString(KEY_PROFILE, value.name) }

    private companion object {
        const val FILE_NAME = "guardian-monitor"
        const val KEY_PROFILE = "sensitivity-profile"

        val DEFAULT = SensitivityProfile.BALANCED
    }
}
