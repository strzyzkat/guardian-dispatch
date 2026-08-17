package com.checkyoursenior.guardian.designsystem

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianTypographyTest {
    @Test
    fun `the countdown sizes are docs 05 §2's numbers and not a scale's opinion`() {
        assertEquals(96.sp, AlarmType.Timer)
        assertEquals(72.sp, AlarmType.ActionLabel)
        assertEquals(40.sp, AlarmType.Headline)
        assertEquals(28.sp, AlarmType.Caption)
    }

    @Test
    fun `every text size is sp, including the four that are not in the scale`() {
        val alarm = listOf(AlarmType.Timer, AlarmType.ActionLabel, AlarmType.Headline, AlarmType.Caption)
        val scale = styles().flatMap { (name, style) ->
            listOf("$name fontSize" to style.fontSize, "$name lineHeight" to style.lineHeight)
        }

        alarm.forEach { size -> assertEquals(TextUnitType.Sp, size.type) }
        scale.forEach { (what, size) -> assertEquals(what, TextUnitType.Sp, size.type) }
    }

    @Test
    fun `body text starts above Material's default, because the reader is 78`() {
        assertTrue(
            "bodyLarge is ${GuardianTypography.bodyLarge.fontSize}",
            GuardianTypography.bodyLarge.fontSize.value >= MATERIAL_BODY_LARGE_SP + 1,
        )
        assertTrue(
            "bodyMedium is ${GuardianTypography.bodyMedium.fontSize}",
            GuardianTypography.bodyMedium.fontSize.value >= MATERIAL_BODY_LARGE_SP,
        )
    }

    @Test
    fun `line height leaves room for the line`() {
        styles().forEach { (name, style) ->
            assertTrue(
                "$name has lineHeight ${style.lineHeight} for fontSize ${style.fontSize}",
                style.lineHeight.value > style.fontSize.value,
            )
        }
    }

    private companion object {
        const val MATERIAL_BODY_LARGE_SP = 16f

        fun styles(): List<Pair<String, TextStyle>> = listOf(
            "displayLarge" to GuardianTypography.displayLarge,
            "headlineLarge" to GuardianTypography.headlineLarge,
            "headlineMedium" to GuardianTypography.headlineMedium,
            "titleLarge" to GuardianTypography.titleLarge,
            "titleMedium" to GuardianTypography.titleMedium,
            "bodyLarge" to GuardianTypography.bodyLarge,
            "bodyMedium" to GuardianTypography.bodyMedium,
            "labelLarge" to GuardianTypography.labelLarge,
            "labelMedium" to GuardianTypography.labelMedium,
        )
    }
}
