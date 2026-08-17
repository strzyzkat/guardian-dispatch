package com.checkyoursenior.guardian.feature.countdown

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class FalseAlarmQuestionScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var falseAlarms = 0
    private var realFalls = 0

    private fun show() {
        compose.setContent {
            GuardianTheme {
                FalseAlarmQuestionScreen(
                    onFalseAlarm = { falseAlarms++ },
                    onRealFall = { realFalls++ },
                )
            }
        }
    }

    @Test
    fun `the screen says nobody was called before it asks anything`() {
        show()

        compose.onNodeWithText("Guardian did not call anyone.").assertIsDisplayed()
        compose.onNodeWithText("Was that a false alarm?").assertIsDisplayed()
    }

    @Test
    fun `yes reports a false alarm and nothing else`() {
        show()

        compose.onNodeWithTag(TAG_ANSWER_FALSE_ALARM).performClick()

        assertEquals(listOf(1, 0), listOf(falseAlarms, realFalls))
    }

    @Test
    fun `no reports a real fall and nothing else`() {
        show()

        compose.onNodeWithTag(TAG_ANSWER_REAL_FALL).performClick()

        assertEquals(listOf(0, 1), listOf(falseAlarms, realFalls))
    }

    @Test
    fun `both answers are touch targets`() {
        show()

        compose.onNodeWithTag(TAG_ANSWER_FALSE_ALARM).assertHeightIsAtLeast(MINIMUM_TARGET_DP.dp)
        compose.onNodeWithTag(TAG_ANSWER_REAL_FALL).assertHeightIsAtLeast(MINIMUM_TARGET_DP.dp)
    }

    @Test
    fun `the screen announces itself when it replaces the countdown`() {
        show()

        assertEquals(
            LiveRegionMode.Polite,
            compose.onNodeWithTag(TAG_ANSWER_HEADLINE).fetchSemanticsNode()
                .config[SemanticsProperties.LiveRegion],
        )
    }

    private companion object {
        const val MINIMUM_TARGET_DP = 56
    }
}
