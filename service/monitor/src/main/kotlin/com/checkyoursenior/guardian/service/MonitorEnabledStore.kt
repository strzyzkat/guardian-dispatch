package com.checkyoursenior.guardian.service

import android.content.Context

interface MonitorEnabledStore {
    val enabled: Boolean

    fun setEnabled(value: Boolean): Boolean
}

class SharedPreferencesMonitorEnabledStore(context: Context) : MonitorEnabledStore {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override val enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false)

    override fun setEnabled(value: Boolean): Boolean =
        preferences.commitChecked { putBoolean(KEY_ENABLED, value) }

    private companion object {
        const val FILE_NAME = "guardian-monitor"
        const val KEY_ENABLED = "monitoring-enabled"
    }
}
