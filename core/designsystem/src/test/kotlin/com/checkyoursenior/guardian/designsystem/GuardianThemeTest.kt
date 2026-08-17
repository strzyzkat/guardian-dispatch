package com.checkyoursenior.guardian.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.TextUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class GuardianThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `it provides this app's scheme rather than Material's baseline`() {
        var scheme: ColorScheme? = null
        compose.setContent {
            GuardianTheme(darkTheme = false) { scheme = MaterialTheme.colorScheme }
        }

        assertEquals(GuardianLightColorScheme.primary, requireNotNull(scheme).primary)
        assertEquals(GuardianLightColorScheme.surface, scheme?.surface)
    }

    @Test
    fun `it provides this app's type scale, not Material's 16 sp body`() {
        var body: TextUnit? = null
        compose.setContent {
            GuardianTheme { body = MaterialTheme.typography.bodyLarge.fontSize }
        }

        assertEquals(GuardianTypography.bodyLarge.fontSize, body)
    }

    @Test
    fun `docs 05 §3's status colours follow the theme`() {
        var light: GuardianStatusColors? = null
        var dark: GuardianStatusColors? = null
        compose.setContent {
            GuardianTheme(darkTheme = false) { light = LocalGuardianStatusColors.current }
            GuardianTheme(darkTheme = true) { dark = LocalGuardianStatusColors.current }
        }

        assertEquals(GuardianLightStatusColors, light)
        assertEquals(GuardianDarkStatusColors, dark)
    }

    @Test
    fun `docs 05 §2's alarm colours are the same in light and in dark`() {
        var light: GuardianAlarmColors? = null
        var dark: GuardianAlarmColors? = null
        compose.setContent {
            GuardianTheme(darkTheme = false) { light = LocalGuardianAlarmColors.current }
            GuardianTheme(darkTheme = true) { dark = LocalGuardianAlarmColors.current }
        }

        assertEquals(GuardianAlarmPalette, light)
        assertEquals("a person must recognise this screen before reading it", light, dark)
    }

    @Test
    fun `a screen outside the theme fails loudly rather than picking a default`() {
        val thrown = assertThrows(IllegalStateException::class.java) {
            compose.setContent { LocalGuardianStatusColors.current }
        }

        assertEquals(true, thrown.message?.contains("GuardianTheme"))
    }

    @Test
    @Config(qualifiers = "night")
    fun `with no argument it takes dark from the system`() {
        assertEquals(GuardianDarkColorScheme.surface, defaultedSurface())
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `with no argument it takes light from the system`() {
        assertEquals(GuardianLightColorScheme.surface, defaultedSurface())
    }

    private fun defaultedSurface(): Color {
        var surface: Color? = null
        compose.setContent {
            GuardianTheme { surface = MaterialTheme.colorScheme.surface }
        }
        return requireNotNull(surface)
    }
}
