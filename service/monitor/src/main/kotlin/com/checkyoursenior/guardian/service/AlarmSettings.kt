package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.siren.SirenConfig
import kotlin.math.ceil

interface AlarmSettings {
    val countdownSeconds: Int

    fun setCountdownSeconds(value: Int): Boolean

    val sirenVolumePercent: Int

    fun setSirenVolumePercent(value: Int): Boolean

    val countdownDurationNanos: Long
        get() = countdownSeconds * CountdownConfig.NANOS_PER_SECOND

    val sirenMaxVolume: Float
        get() = sirenVolumePercent / PERCENT_FULL_SCALE

    companion object {
        @Suppress("MagicNumber")
        val COUNTDOWN_SECONDS: List<Int> = listOf(20, 30, 60)

        const val DEFAULT_COUNTDOWN_SECONDS: Int = 30

        const val DEFAULT_SIREN_VOLUME_PERCENT: Int = 100

        val MIN_SIREN_VOLUME_PERCENT: Int =
            ceil(SirenConfig().startVolume * PERCENT_FULL_SCALE).toInt()

        internal const val PERCENT_FULL_SCALE: Float = 100f
    }
}

class SharedPreferencesAlarmSettings(context: Context) : AlarmSettings {
    private val preferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override val countdownSeconds: Int
        get() {
            val stored = preferences.getInt(KEY_COUNTDOWN_SECONDS, AlarmSettings.DEFAULT_COUNTDOWN_SECONDS)
            return if (stored in AlarmSettings.COUNTDOWN_SECONDS) stored else AlarmSettings.DEFAULT_COUNTDOWN_SECONDS
        }

    override fun setCountdownSeconds(value: Int): Boolean =
        preferences.commitChecked { putInt(KEY_COUNTDOWN_SECONDS, value) }

    override val sirenVolumePercent: Int
        get() = preferences
            .getInt(KEY_SIREN_VOLUME_PERCENT, AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT)
            .coerceIn(AlarmSettings.MIN_SIREN_VOLUME_PERCENT, AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT)

    override fun setSirenVolumePercent(value: Int): Boolean =
        preferences.commitChecked { putInt(KEY_SIREN_VOLUME_PERCENT, value) }

    private companion object {
        const val FILE_NAME = "guardian-monitor"
        const val KEY_COUNTDOWN_SECONDS = "countdown-seconds"
        const val KEY_SIREN_VOLUME_PERCENT = "siren-volume-percent"
    }
}
