package com.checkyoursenior.guardian

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class TalkBackSemanticsScreenTest(private val screen: ScreenSample) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `every actionable element says what it does`() {
        compose.setContent { GuardianTheme { screen.content() } }
        compose.waitForIdle()

        val unlabelled = compose.onRoot().fetchSemanticsNode()
            .flatten()
            .filter { it.config.contains(SemanticsActions.OnClick) }
            .filter { it.announcement().isBlank() }

        assertTrue(
            "${screen.name}: ${unlabelled.size} actionable element(s) announce nothing to TalkBack — " +
                "every node wants a contentDescription or a text",
            unlabelled.isEmpty(),
        )
    }

    @Test
    fun `nothing carries a blank content description`() {
        compose.setContent { GuardianTheme { screen.content() } }
        compose.waitForIdle()

        val blank = compose.onRoot().fetchSemanticsNode()
            .flatten()
            .filter { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)
                    ?.let { descriptions -> descriptions.isNotEmpty() && descriptions.all(String::isBlank) }
                    ?: false
            }

        assertTrue(
            "${screen.name}: ${blank.size} node(s) carry an empty contentDescription, which TalkBack " +
                "stops on and announces as nothing. A decorative icon takes null, not \"\".",
            blank.isEmpty(),
        )
    }

    private fun SemanticsNode.announcement(): String {
        val text = config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
        val description = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
        val label = config.getOrNull(SemanticsActions.OnClick)?.label.orEmpty()
        return (text + description + label).trim()
    }

    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = ScreenSamples.all.map { arrayOf(it) }
    }
}
