package com.checkyoursenior.guardian.designsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianDimensTest {
    @Test
    fun `docs 05 §4's touch target and spacing are the doc's own numbers`() {
        assertEquals(56.dp, GuardianDimens.MinTouchTarget)
        assertEquals(12.dp, GuardianDimens.MinSpacing)
    }

    @Test
    fun `the target is above Material's own minimum rather than equal to it`() {
        assertTrue(GuardianDimens.MinTouchTarget.value > MATERIAL_MIN_TOUCH_TARGET_DP)
    }

    @Test
    fun `spacing sits between nothing and a whole target`() {
        assertTrue(GuardianDimens.MinSpacing.value > 0f)
        assertTrue(GuardianDimens.MinSpacing < GuardianDimens.MinTouchTarget)
        assertTrue(GuardianDimens.ContentSpacing >= GuardianDimens.MinSpacing)
    }

    @Test
    fun `the status icon is big enough to read across a room`() {
        assertTrue(
            "${GuardianDimens.StatusIconSize}",
            GuardianDimens.StatusIconSize.value >= MATERIAL_MIN_TOUCH_TARGET_DP,
        )
    }

    private companion object {
        const val MATERIAL_MIN_TOUCH_TARGET_DP = 48f
    }
}
