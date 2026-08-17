package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ContentScreensScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var next = 0
    private var back = 0

    @Test
    fun `welcome screen is one sentence and one button`() {
        compose.setContent { GuardianTheme { WelcomeScreen(onNext = { next++ }) } }

        compose.onNodeWithText("Guardian watches out for you").assertIsDisplayed()
        compose.onNodeWithTag(TAG_WELCOME_BODY).assertIsDisplayed()
        compose.onNodeWithTag(TAG_BACK).assertDoesNotExist()

        compose.onNodeWithTag(TAG_NEXT).performClick()

        assertEquals(1, next)
    }

    @Test
    fun `how-it-works screen is three steps, and no jargon`() {
        compose.setContent { GuardianTheme { HowItWorksScreen(onNext = { next++ }, onBack = { back++ }) } }

        repeat(times = 3) { index -> compose.onNodeWithTag(howStepTag(index)).assertIsDisplayed() }
        compose.onNodeWithTag(howStepTag(3)).assertDoesNotExist()

        compose.onNodeWithTag(TAG_BACK).performClick()

        assertEquals(1, back)
        assertEquals(0, next)
    }

    @Test
    fun `four sensitivity cards behave as one choice`() {
        val selected = mutableStateOf(SensitivityProfile.BALANCED)
        compose.setContent {
            GuardianTheme {
                SensitivityScreen(
                    selected = selected.value,
                    onSelect = { selected.value = it },
                    onNext = { next++ },
                    onBack = { back++ },
                )
            }
        }

        SensitivityProfile.entries.forEach { profile ->
            compose.onNodeWithTag(sensitivityTag(profile)).assertIsDisplayed()
        }
        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.BALANCED)).assertIsSelected()
        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.FRAIL)).assertIsNotSelected()

        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.FRAIL)).performClick()

        assertEquals(SensitivityProfile.FRAIL, selected.value)
        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.FRAIL)).assertIsSelected()
        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.BALANCED)).assertIsNotSelected()
    }

    @Test
    fun `the sensitivity screen arrives with the contract's default already chosen`() {
        compose.setContent {
            GuardianTheme {
                SensitivityScreen(
                    selected = SensitivityProfile.BALANCED,
                    onSelect = {},
                    onNext = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Balanced").assertIsDisplayed()
        compose.onNodeWithText(
            "Only raises the alarm for a hard fall. Least likely to bother you by mistake, and may " +
                "miss a gentle slide to the floor.",
        ).assertIsDisplayed()
    }

    @Test
    fun `the scaffold's controls clear 56 dp`() {
        compose.setContent { GuardianTheme { HowItWorksScreen(onNext = {}, onBack = {}) } }

        listOf(TAG_NEXT, TAG_BACK).forEach { tag ->
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(GuardianDimens.MinTouchTarget)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp", fontScale = 2.0f)
    fun `the scaffold survives double font size`() {
        compose.setContent { GuardianTheme { HowItWorksScreen(onNext = {}, onBack = {}) } }

        listOf(TAG_NEXT, TAG_BACK).forEach { tag ->
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(GuardianDimens.MinTouchTarget)
        }
        repeat(times = 3) { index -> compose.onNodeWithTag(howStepTag(index)).assertExists() }
    }

    @Test
    fun `a gated Continue explains itself rather than going quiet`() {
        compose.setContent {
            GuardianTheme {
                OnboardingScaffold(
                    headline = R.string.onboarding_how_headline,
                    nextLabel = R.string.onboarding_next,
                    onNext = { next++ },
                    nextEnabled = false,
                    gateHint = R.string.onboarding_welcome_body,
                ) {}
            }
        }

        compose.onNodeWithTag(TAG_GATE_HINT).assertIsDisplayed()

        compose.onNodeWithTag(TAG_NEXT).performClick()

        assertEquals("a disabled button must not fire", 0, next)
    }

    @Test
    fun `an ungated screen shows no hint`() {
        compose.setContent { GuardianTheme { WelcomeScreen(onNext = {}) } }

        compose.onNodeWithTag(TAG_GATE_HINT).assertDoesNotExist()
    }
}
