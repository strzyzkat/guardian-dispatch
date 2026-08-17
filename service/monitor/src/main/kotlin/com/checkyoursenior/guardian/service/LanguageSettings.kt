package com.checkyoursenior.guardian.service

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    POLISH("pl"),
    ;

    companion object {
        fun ofTag(tag: String?): AppLanguage = entries.firstOrNull { it != SYSTEM && it.tag == tag } ?: SYSTEM
    }
}

interface LanguageSettings {
    val canChoose: Boolean

    var language: AppLanguage

    companion object {
        fun forPhone(context: Context): LanguageSettings {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return FollowsPhoneLanguageSettings()
            val locales = context.applicationContext.getSystemService(LocaleManager::class.java)
                ?: return FollowsPhoneLanguageSettings()
            return PerAppLanguageSettings(locales)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class PerAppLanguageSettings(private val locales: LocaleManager) : LanguageSettings {
    override val canChoose: Boolean get() = true

    override var language: AppLanguage
        get() {
            val applied = locales.applicationLocales
            return if (applied.isEmpty) AppLanguage.SYSTEM else AppLanguage.ofTag(applied[0].language)
        }
        set(value) {
            locales.applicationLocales = LocaleList.forLanguageTags(value.tag)
        }
}

internal class FollowsPhoneLanguageSettings : LanguageSettings {
    override val canChoose: Boolean get() = false

    override var language: AppLanguage
        get() = AppLanguage.SYSTEM
        set(value) = Unit
}
