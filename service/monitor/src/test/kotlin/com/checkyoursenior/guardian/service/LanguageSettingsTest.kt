package com.checkyoursenior.guardian.service

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.os.LocaleList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class LanguageSettingsTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun settings() = LanguageSettings.forPhone(context)

    private fun platformLocales(): LocaleManager =
        context.getSystemService(LocaleManager::class.java)

    @Test
    fun `a phone with the API can choose`() {
        assertTrue(settings().canChoose)
    }

    @Test
    fun `no override reads as following the phone`() {
        assertEquals(AppLanguage.SYSTEM, settings().language)
    }

    @Test
    fun `a chosen language is written to the platform and read back`() {
        val settings = settings()

        settings.language = AppLanguage.POLISH

        assertEquals("pl", platformLocales().applicationLocales[0].language)
        assertEquals(AppLanguage.POLISH, settings.language)
    }

    @Test
    fun `choosing the system language clears the override`() {
        val settings = settings()
        settings.language = AppLanguage.POLISH

        settings.language = AppLanguage.SYSTEM

        assertTrue(platformLocales().applicationLocales.isEmpty)
        assertEquals(AppLanguage.SYSTEM, settings.language)
    }

    @Test
    fun `a language this build does not speak reads as following the phone`() {
        platformLocales().applicationLocales = LocaleList.forLanguageTags("de-DE")

        assertEquals(AppLanguage.SYSTEM, settings().language)
    }

    @Test
    fun `a region subtag still reads as its language`() {
        platformLocales().applicationLocales = LocaleList.forLanguageTags("pl-PL")

        assertEquals(AppLanguage.POLISH, settings().language)
    }

    @Test
    fun `english is offered and round-trips like polish`() {
        val settings = settings()

        settings.language = AppLanguage.ENGLISH

        assertEquals(AppLanguage.ENGLISH, settings.language)
    }

    @Test
    @Config(sdk = [26])
    fun `a phone below API 33 cannot choose and does not pretend to`() {
        val settings = settings()

        assertFalse(settings.canChoose)
        assertEquals(AppLanguage.SYSTEM, settings.language)

        settings.language = AppLanguage.POLISH

        assertEquals(AppLanguage.SYSTEM, settings.language)
    }

    @Test
    fun `the system option carries the tag that clears an override`() {
        assertEquals("", AppLanguage.SYSTEM.tag)
        assertTrue(LocaleList.forLanguageTags(AppLanguage.SYSTEM.tag).isEmpty)
    }

    @Test
    fun `an absent tag reads as following the phone`() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.ofTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.ofTag(""))
    }

    @Test
    fun `a phone with the API but no LocaleManager cannot choose either`() {
        val settings = LanguageSettings.forPhone(ContextWithoutLocaleManager(context))

        assertFalse(settings.canChoose)
        assertEquals(AppLanguage.SYSTEM, settings.language)
    }

    private class ContextWithoutLocaleManager(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext(): Context = this
        override fun getSystemService(name: String): Any? =
            if (name == Context.LOCALE_SERVICE) null else super.getSystemService(name)
    }
}
