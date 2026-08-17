package com.checkyoursenior.guardian

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "pl-rPL-w411dp-h891dp")
class PolishScreenTest(private val screen: ScreenSample, private val sentence: String) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the screen is in Polish on a Polish phone`() {
        compose.setContent { GuardianTheme { screen.content() } }
        compose.waitForIdle()

        val rendered = compose.onRoot().fetchSemanticsNode().flattenText()

        assertTrue(
            "${screen.name} did not render \"$sentence\" under pl-rPL. Rendered: $rendered",
            rendered.any { it == sentence },
        )
    }

    private fun SemanticsNode.flattenText(): List<String> =
        (config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) +
            children.flatMap { it.flattenText() }

    @Test
    fun `every sentence in this map belongs to a screen that still exists`() {
        val names = ScreenSamples.all.map { it.name }.toSet()

        assertEquals(
            "these sentences name no sample, so they assert nothing: ${SENTENCES.keys - names}",
            emptySet<String>(),
            SENTENCES.keys - names,
        )
    }

    companion object {
        private val SENTENCES = mapOf(
            "countdown" to "Czy to był upadek?",
            "home" to "Guardian czuwa",
            "contacts" to "Kogo powiadomić",
            "settings" to "Ustawienia",
            "diagnostics" to "Diagnostyka",
            "incidents" to "Co się wydarzyło",
            "incident-detail" to "Co się stało",
            "onboarding-welcome" to "Guardian czuwa nad Tobą",
            "onboarding-how" to "Jak to działa",
            "onboarding-sensitivity" to "Jak ostrożny ma być Guardian?",
            "onboarding-contacts" to "Kogo ma powiadomić Guardian?",
            "onboarding-selftest" to "Sprawdźmy, że to działa",
            "onboarding-permissions" to "…także gdy Guardian jest zamknięty",
            "home-contacts-unreadable" to
                "Guardian nie może odczytać Twoich kontaktów alarmowych, " +
                "więc nie ma kogo powiadomić. Otwórz „Kogo powiadomić”.",
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = ScreenSamples.all
            .filter { it.name in SENTENCES }
            .map { arrayOf(it, SENTENCES.getValue(it.name)) }
    }
}
