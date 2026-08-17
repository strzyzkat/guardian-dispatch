package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PermissionScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var allowed = 0
    private var skipped = 0
    private val step = mutableStateOf(PermissionStep.FINE_LOCATION)

    private fun show(initial: PermissionStep = PermissionStep.FINE_LOCATION) {
        step.value = initial
        compose.setContent {
            GuardianTheme {
                PermissionScreen(
                    step = step.value,
                    stepNumber = 3,
                    stepCount = PermissionStep.entries.size,
                    onAllow = { allowed++ },
                    onSkip = { skipped++ },
                )
            }
        }
    }

    @Test
    fun `shows one ask, in its own words and the doc's`() {
        show(PermissionStep.FINE_LOCATION)

        compose.onNodeWithText("Let your contacts find you").assertIsDisplayed()
        compose.onNodeWithText("So your contacts know where you are.").assertIsDisplayed()
        compose.onNodeWithText("So we can tell walking from falling.").assertDoesNotExist()
    }

    @Test
    fun `Why expander starts closed and opens on a tap`() {
        show(PermissionStep.FINE_LOCATION)

        compose.onNodeWithTag(TAG_WHY_BODY).assertDoesNotExist()

        compose.onNodeWithTag(TAG_WHY_TOGGLE).performClick()

        compose.onNodeWithTag(TAG_WHY_BODY).assertIsDisplayed()
        compose.onNodeWithText(
            "If Guardian raises the alarm, it sends your contacts a map link so they know where to " +
                "come. Without it they get the message but not the place. Guardian never sends your " +
                "location at any other time.",
        ).assertIsDisplayed()

        compose.onNodeWithTag(TAG_WHY_TOGGLE).performClick()

        compose.onNodeWithTag(TAG_WHY_BODY).assertDoesNotExist()
    }

    @Test
    fun `the expander closes again when the next ask arrives`() {
        show(PermissionStep.FINE_LOCATION)
        compose.onNodeWithTag(TAG_WHY_TOGGLE).performClick()
        compose.onNodeWithTag(TAG_WHY_BODY).assertIsDisplayed()

        step.value = PermissionStep.SEND_SMS
        compose.waitForIdle()

        compose.onNodeWithTag(TAG_WHY_BODY).assertDoesNotExist()
        compose.onNodeWithText("Let Guardian text your contacts").assertIsDisplayed()
    }

    @Test
    fun `offers Skip for now on an ask that has one`() {
        show(PermissionStep.SEND_SMS)

        compose.onNodeWithTag(TAG_SKIP).assertIsDisplayed()

        compose.onNodeWithTag(TAG_SKIP).performClick()

        assertEquals(1, skipped)
        assertEquals(0, allowed)
    }

    @Test
    fun `one unskippable ask offers no Skip button at all`() {
        show(PermissionStep.NOTIFICATIONS)

        compose.onNodeWithTag(TAG_SKIP).assertDoesNotExist()
        compose.onNodeWithText("Skip for now").assertDoesNotExist()
        compose.onNodeWithTag(TAG_ALLOW).assertIsDisplayed()
    }

    @Test
    fun `allowing reports allowing and nothing else`() {
        show(PermissionStep.NOTIFICATIONS)

        compose.onNodeWithTag(TAG_ALLOW).performClick()

        assertEquals(1, allowed)
        assertEquals(0, skipped)
    }

    @Test
    fun `every control is at least 56 dp tall`() {
        show(PermissionStep.SEND_SMS)

        listOf(TAG_ALLOW, TAG_SKIP, TAG_WHY_TOGGLE).forEach { tag ->
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(GuardianDimens.MinTouchTarget)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp", fontScale = 2.0f)
    fun `the controls keep their size at double font size`() {
        show(PermissionStep.SEND_SMS)

        listOf(TAG_ALLOW, TAG_SKIP).forEach { tag ->
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(GuardianDimens.MinTouchTarget)
        }
    }

    @Test
    fun `the flow says how much of it is left`() {
        show(PermissionStep.FINE_LOCATION)

        compose.onNodeWithText("Step 3 of 7").assertIsDisplayed()
    }

    @Test
    fun `all seven asks have copy, and no two share a string`() {
        val copies = PermissionStep.entries.map(::copyFor)

        assertEquals(PermissionStep.entries.size, copies.size)
        listOf(
            "headline" to copies.map { it.headline },
            "rationale" to copies.map { it.rationale },
            "why" to copies.map { it.why },
        ).forEach { (what, ids) ->
            assertEquals("two asks share a $what", ids.size, ids.toSet().size)
        }
    }
}
