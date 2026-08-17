package com.checkyoursenior.guardian

import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.AppLanguage
import com.checkyoursenior.guardian.service.DormancySettings
import com.checkyoursenior.guardian.service.LanguageSettings
import com.checkyoursenior.guardian.service.SensitivitySettings

internal class RecordingAlarmSettings : AlarmSettings {
    val writes = mutableListOf<Pair<String, Int>>()

    var countdownAnswer: Int = AlarmSettings.DEFAULT_COUNTDOWN_SECONDS
    var volumeAnswer: Int = AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT

    var answerAfterWrite: ((Int) -> Int)? = null

    var writable: Boolean = true

    override val countdownSeconds: Int
        get() = countdownAnswer

    override fun setCountdownSeconds(value: Int): Boolean {
        writes += "countdown" to value
        answerAfterWrite?.let { countdownAnswer = it(value) }
        return writable
    }

    override val sirenVolumePercent: Int
        get() = volumeAnswer

    override fun setSirenVolumePercent(value: Int): Boolean {
        writes += "volume" to value
        return writable
    }
}

internal class RecordingLanguageSettings(
    override val canChoose: Boolean = true,
    var languageAnswer: AppLanguage = AppLanguage.SYSTEM,
) : LanguageSettings {
    val writes = mutableListOf<AppLanguage>()

    var answerAfterWrite: ((AppLanguage) -> AppLanguage)? = { it }

    override var language: AppLanguage
        get() = languageAnswer
        set(value) {
            writes += value
            answerAfterWrite?.let { languageAnswer = it(value) }
        }
}

internal class RecordingSensitivitySettingsStore(
    override var profile: SensitivityProfile = SensitivityProfile.BALANCED,
    var writable: Boolean = true,
) : SensitivitySettings {
    override fun setProfile(value: SensitivityProfile): Boolean {
        profile = value
        return writable
    }
}

internal class RecordingDormancySettings(
    override var dormantTierEnabled: Boolean = true,
    var writable: Boolean = true,
) : DormancySettings {
    override fun setDormantTierEnabled(value: Boolean): Boolean {
        dormantTierEnabled = value
        return writable
    }
}
