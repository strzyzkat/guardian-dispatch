package com.checkyoursenior.guardian.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test
    fun `black on white is the maximum the scale has`() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), TOLERANCE)
    }

    @Test
    fun `a colour against itself is 1 to 1`() {
        assertEquals(1.0, contrastRatio(Color.White, Color.White), TOLERANCE)
        assertEquals(1.0, contrastRatio(GUARDIAN_GREEN, GUARDIAN_GREEN), TOLERANCE)
    }

    @Test
    fun `it does not care which argument is the lighter one`() {
        assertEquals(
            contrastRatio(Color.Black, Color.White),
            contrastRatio(Color.White, Color.Black),
            TOLERANCE,
        )
    }

    @Test
    fun `the reference pair either side of 4_5 to 1 lands either side of it`() {
        val passes = contrastRatio(Color(0xFF767676), Color.White)
        val fails = contrastRatio(Color(0xFF777777), Color.White)

        assertEquals(4.54, passes, NEAR)
        assertEquals(4.48, fails, NEAR)
        assertTrue("$passes must clear the text threshold", passes >= TEXT_MINIMUM_RATIO)
        assertTrue("$fails must not clear the text threshold", fails < TEXT_MINIMUM_RATIO)
    }

    @Test
    fun `the channels are weighted the way the eye weights them`() {
        assertTrue(relativeLuminance(Color.Green) > relativeLuminance(Color.Red))
        assertTrue(relativeLuminance(Color.Red) > relativeLuminance(Color.Blue))
        assertEquals(0.0, relativeLuminance(Color.Black), TOLERANCE)
        assertEquals(1.0, relativeLuminance(Color.White), TOLERANCE)
    }

    @Test
    fun `the near-black end uses the linear segment rather than the power curve`() {
        val nearBlack = relativeLuminance(Color(0xFF050505))

        assertTrue("$nearBlack", nearBlack > 0.0)
        assertEquals(0.00151, nearBlack, NEAR_ZERO)
    }

    private companion object {
        const val TOLERANCE = 0.001
        const val NEAR = 0.01
        const val NEAR_ZERO = 0.0001
        val GUARDIAN_GREEN = Color(0xFF006E1C)
    }
}
