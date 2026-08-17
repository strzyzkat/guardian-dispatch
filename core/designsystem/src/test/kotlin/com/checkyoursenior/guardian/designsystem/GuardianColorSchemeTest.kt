package com.checkyoursenior.guardian.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianColorSchemeTest {
    @Test
    fun `every text pair in the light scheme clears 4_5 to 1`() {
        assertTextPairs("light", GuardianLightColorScheme)
    }

    @Test
    fun `every text pair in the dark scheme clears 4_5 to 1`() {
        assertTextPairs("dark", GuardianDarkColorScheme)
    }

    @Test
    fun `outlines and dividers clear 3 to 1 in both schemes`() {
        listOf("light" to GuardianLightColorScheme, "dark" to GuardianDarkColorScheme)
            .forEach { (name, scheme) ->
                assertRatio("$name outline on surface", scheme.outline, scheme.surface, NON_TEXT_MINIMUM_RATIO)
                assertRatio(
                    "$name outlineVariant on surface",
                    scheme.outlineVariant,
                    scheme.surface,
                    NON_TEXT_MINIMUM_RATIO,
                )
            }
    }

    @Test
    fun `every status colour is legible as text and inside its own card`() {
        listOf(
            "light" to (GuardianLightStatusColors to GuardianLightColorScheme),
            "dark" to (GuardianDarkStatusColors to GuardianDarkColorScheme),
        ).forEach { (name, pair) ->
            val (status, scheme) = pair
            statesOf(status).forEach { (state, palette) ->
                assertRatio("$name $state content on surface", palette.content, scheme.surface, TEXT_MINIMUM_RATIO)
                assertRatio("$name $state onContainer", palette.onContainer, palette.container, TEXT_MINIMUM_RATIO)
                assertRatio(
                    "$name $state container on surface",
                    palette.container,
                    scheme.surface,
                    CARD_MINIMUM_RATIO,
                )
            }
        }
    }

    @Test
    fun `the four states are four different colours, which is all a palette can promise`() {
        listOf("light" to GuardianLightStatusColors, "dark" to GuardianDarkStatusColors)
            .forEach { (name, status) ->
                val accents = statesOf(status).map { (_, palette) -> palette.content }

                assertEquals("$name has a duplicated status accent", accents.size, accents.toSet().size)
            }
    }

    @Test
    fun `the countdown screen is legible, and its button has a findable edge`() {
        val alarm = GuardianAlarmPalette

        assertRatio("alarm text", alarm.onSurface, alarm.surface, TEXT_MINIMUM_RATIO)
        assertRatio("alarm action label", alarm.onAction, alarm.action, TEXT_MINIMUM_RATIO)
        assertRatio("alarm action against its ground", alarm.action, alarm.surface, NON_TEXT_MINIMUM_RATIO)
    }

    @Test
    fun `the countdown text is held to AAA rather than to the minimum`() {
        assertRatio("alarm text at AAA", GuardianAlarmPalette.onSurface, GuardianAlarmPalette.surface, AAA_RATIO)
    }

    private fun assertTextPairs(name: String, scheme: ColorScheme) {
        textPairs(scheme).forEach { (label, pair) ->
            assertRatio("$name $label", pair.first, pair.second, TEXT_MINIMUM_RATIO)
        }
    }

    private fun assertRatio(what: String, foreground: Color, background: Color, minimum: Double) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            "$what is %.2f:1, below the %.1f:1".format(ratio, minimum),
            ratio >= minimum,
        )
    }

    private companion object {
        const val CARD_MINIMUM_RATIO = 1.2

        const val AAA_RATIO = 7.0

        fun textPairs(scheme: ColorScheme): List<Pair<String, Pair<Color, Color>>> = listOf(
            "onBackground on background" to (scheme.onBackground to scheme.background),
            "onSurface on surface" to (scheme.onSurface to scheme.surface),
            "onSurfaceVariant on surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
            "onSurfaceVariant on surface" to (scheme.onSurfaceVariant to scheme.surface),
            "onPrimary on primary" to (scheme.onPrimary to scheme.primary),
            "onPrimaryContainer on primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
            "onSecondary on secondary" to (scheme.onSecondary to scheme.secondary),
            "onSecondaryContainer on secondaryContainer" to
                (scheme.onSecondaryContainer to scheme.secondaryContainer),
            "onTertiary on tertiary" to (scheme.onTertiary to scheme.tertiary),
            "onTertiaryContainer on tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
            "onError on error" to (scheme.onError to scheme.error),
            "onErrorContainer on errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
            "onInverseSurface on inverseSurface" to (scheme.inverseOnSurface to scheme.inverseSurface),
            "primary on surface" to (scheme.primary to scheme.surface),
            "error on surface" to (scheme.error to scheme.surface),
        )

        fun statesOf(colors: GuardianStatusColors): List<Pair<String, StatusPalette>> = listOf(
            "monitoring" to colors.monitoring,
            "paused" to colors.paused,
            "degraded" to colors.degraded,
            "problem" to colors.problem,
        )
    }
}
