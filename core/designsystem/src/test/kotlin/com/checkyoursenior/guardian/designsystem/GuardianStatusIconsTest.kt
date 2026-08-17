package com.checkyoursenior.guardian.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianStatusIconsTest {
    private val drawn = listOf(
        GuardianStatusIcons.ShieldCheck,
        GuardianStatusIcons.ShieldAlert,
        GuardianStatusIcons.Pause,
    )

    @Test
    fun `drawn glyphs are on Material's own grid`() {
        val alert = Icons.Default.Warning

        drawn.forEach { icon ->
            assertEquals("${icon.name} width", alert.defaultWidth, icon.defaultWidth)
            assertEquals("${icon.name} height", alert.defaultHeight, icon.defaultHeight)
            assertEquals("${icon.name} viewport width", alert.viewportWidth, icon.viewportWidth, 0f)
            assertEquals("${icon.name} viewport height", alert.viewportHeight, icon.viewportHeight, 0f)
        }
    }

    @Test
    fun `every drawn glyph has an outline`() {
        drawn.forEach { icon ->
            assertTrue("${icon.name} draws nothing", icon.root.iterator().hasNext())
        }
    }

    @Test
    fun `the glyphs are named`() {
        drawn.forEach { icon: ImageVector ->
            assertTrue("an unnamed glyph: $icon", icon.name.startsWith("Guardian."))
        }
    }
}
