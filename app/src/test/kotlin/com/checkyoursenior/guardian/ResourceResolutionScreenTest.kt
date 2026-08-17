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
@Config(qualifiers = "w411dp-h891dp")
class ResourceResolutionScreenTest(private val screen: ScreenSample, private val sentence: String) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the strings a feature module ships survive the merge into the app`() {
        compose.setContent { GuardianTheme { screen.content() } }
        compose.waitForIdle()

        val rendered = compose.onRoot().fetchSemanticsNode().flattenText()

        assertTrue(
            "${screen.name} did not render \"$sentence\" — a library string resolved to another " +
                "value. Rendered: $rendered",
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
            "home" to "What has happened",
            "contacts" to "Who to tell",
            "settings" to "How carefully Guardian watches",
            "diagnostics" to "Rejected candidates",
            "onboarding-welcome" to "Guardian watches out for you",
            "countdown" to "Did you fall?",
            "incidents" to "What has happened",
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = ScreenSamples.all
            .filter { it.name in SENTENCES }
            .map { arrayOf(it, SENTENCES.getValue(it.name)) }
    }
}
