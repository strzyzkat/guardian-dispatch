package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.power.OemBatteryKiller
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class OemGuidanceScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(step: PermissionStep, killer: OemBatteryKiller) {
        compose.setContent {
            GuardianTheme {
                PermissionScreen(
                    step = step,
                    stepNumber = 6,
                    stepCount = 7,
                    onAllow = {},
                    onSkip = {},
                    oemGuidance = killer,
                )
            }
        }
    }

    @Test
    fun `a Xiaomi is told about Autostart by name`() {
        show(PermissionStep.BATTERY_OPTIMISATION, OemBatteryKiller.XIAOMI)

        compose.onNodeWithTag(TAG_OEM_GUIDANCE).assertIsDisplayed()
        compose.onNodeWithText("Your phone needs one more thing").assertIsDisplayed()
        compose.onNodeWithText(
            "Xiaomi phones also have their own setting called Autostart. Guardian needs it switched " +
                "on, or the phone will close it when the screen goes off.",
        ).assertIsDisplayed()
    }

    @Test
    fun `each known family is named in its own words`() {
        show(PermissionStep.BATTERY_OPTIMISATION, OemBatteryKiller.HUAWEI)

        compose.onNodeWithText(
            "Huawei phones also have a list called Protected apps. Guardian needs to be on it, " +
                "or the phone will close it when the screen locks.",
        ).assertIsDisplayed()
    }

    @Test
    fun `a phone with no known killer is told nothing extra`() {
        show(PermissionStep.BATTERY_OPTIMISATION, OemBatteryKiller.NONE)

        compose.onNodeWithTag(TAG_OEM_GUIDANCE).assertDoesNotExist()
    }

    @Test
    fun `the guidance appears only on the step it is about`() {
        show(PermissionStep.BACKGROUND_LOCATION, OemBatteryKiller.XIAOMI)

        compose.onNodeWithTag(TAG_OEM_GUIDANCE).assertDoesNotExist()
    }
}
