package com.checkyoursenior.guardian.feature.countdown

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.checkyoursenior.guardian.designsystem.AlarmType
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class CountdownScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var cancels = 0
    private var dispatches = 0

    private val state = mutableStateOf(counting(remainingSeconds = 30))

    private fun show(initial: CountdownUiState = counting(remainingSeconds = 30)) {
        state.value = initial
        compose.setContent {
            GuardianTheme {
                CountdownScreen(
                    state = state.value,
                    onCancel = { cancels++ },
                    onDispatchNow = { dispatches++ },
                )
            }
        }
    }

    private fun moveTo(next: CountdownUiState) {
        state.value = next
        compose.waitForIdle()
    }

    @Test
    fun the_remaining_seconds_are_shown_as_a_number() {
        show(counting(remainingSeconds = 24))

        compose.onNodeWithTag(TAG_TIMER).assertIsDisplayed()
        compose.onNodeWithText("24").assertIsDisplayed()
    }

    @Test
    fun the_type_sizes_are_the_ones_the_requirement_names() {
        assertTrue("the floor is 72 sp, the timer is ${AlarmType.Timer}", AlarmType.Timer.value >= MINIMUM_ALARM_SP)
        assertTrue(
            "the button label is 72 sp, the action label is ${AlarmType.ActionLabel}",
            AlarmType.ActionLabel.value >= MINIMUM_ALARM_SP,
        )
    }

    @Test
    fun the_cancel_button_covers_at_least_thirty_five_percent_of_the_screen() {
        show(counting(remainingSeconds = 24))

        assertAtLeastThirtyFivePercentOfTheScreen()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp", fontScale = 2.0f)
    fun the_cancel_button_holds_its_share_of_the_screen_at_double_font_size() {
        show(counting(remainingSeconds = 24))

        assertAtLeastThirtyFivePercentOfTheScreen()
    }

    @Test
    fun a_single_tap_anywhere_in_the_big_button_cancels() {
        show(counting(remainingSeconds = 24))

        compose.onNodeWithTag(TAG_CANCEL).performClick()

        assertEquals(1, cancels)
        assertEquals(0, dispatches)
    }

    @Test
    fun the_secondary_action_skips_the_countdown_and_is_not_the_cancel() {
        show(counting(remainingSeconds = 24))

        compose.onNodeWithTag(TAG_DISPATCH_NOW).performClick()

        assertEquals(1, dispatches)
        assertEquals(0, cancels)
    }

    @Test
    fun the_headline_and_both_captions_are_whole_strings_from_resources() {
        show(counting(remainingSeconds = 9))

        compose.onNodeWithText("Did you fall?").assertIsDisplayed()
        compose.onNodeWithText("Calling help in").assertIsDisplayed()
        compose.onNodeWithText("seconds").assertIsDisplayed()
        compose.onNodeWithText("I'M OK").assertIsDisplayed()
        compose.onNodeWithText("Call help NOW").assertIsDisplayed()
    }

    @Test
    fun the_open_phase_keeps_the_big_button_and_relabels_it() {
        show(open())

        compose.onNodeWithText("Help has been called").assertIsDisplayed()
        compose.onNodeWithText("FALSE ALARM").assertIsDisplayed()
        compose.onNodeWithTag(TAG_CANCEL).assertIsDisplayed()

        compose.onNodeWithTag(TAG_CANCEL).performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun the_open_phase_drops_call_help_now_because_there_is_nothing_left_to_skip() {
        show(open())

        compose.onNodeWithTag(TAG_DISPATCH_NOW).assertDoesNotExist()
    }

    @Test
    fun the_open_phase_shows_no_timer() {
        show(open())

        compose.onNodeWithTag(TAG_TIMER).assertDoesNotExist()
    }

    @Test
    fun the_live_region_is_assertive_and_describes_the_countdown_in_a_whole_sentence() {
        show(counting(remainingSeconds = 30))

        assertEquals(
            LiveRegionMode.Assertive,
            compose.onNodeWithTag(TAG_LIVE_REGION).fetchSemanticsNode().config[SemanticsProperties.LiveRegion],
        )
        assertEquals(
            "Calling help in 30 seconds. Tap the large button if you are OK.",
            liveRegionDescription(),
        )
    }

    @Test
    fun the_live_region_says_the_same_thing_for_four_seconds_and_then_a_new_thing() {
        show(counting(remainingSeconds = 30))
        val at30 = liveRegionDescription()

        listOf(29, 28, 27, 26).forEach { seconds ->
            moveTo(counting(remainingSeconds = seconds))
            assertEquals("$seconds s must not re-announce", at30, liveRegionDescription())
        }

        moveTo(counting(remainingSeconds = 25))
        assertNotEquals(at30, liveRegionDescription())
        assertEquals("Calling help in 25 seconds. Tap the large button if you are OK.", liveRegionDescription())
    }

    @Test
    fun an_unchanged_state_leaves_the_screen_exactly_as_it_was() {
        show(counting(remainingSeconds = 26))
        val before = liveRegionDescription()

        moveTo(counting(remainingSeconds = 26))

        assertEquals(before, liveRegionDescription())
        compose.onNodeWithText("26").assertIsDisplayed()
    }

    @Test
    fun the_open_phase_announces_the_retraction_rather_than_a_countdown() {
        show(open())

        assertEquals(
            "Help has been called. Tap the large button if it was a false alarm.",
            liveRegionDescription(),
        )
    }

    private fun assertAtLeastThirtyFivePercentOfTheScreen() {
        val screen = compose.onNodeWithTag(TAG_SCREEN).fetchSemanticsNode().size.height
        val button = compose.onNodeWithTag(TAG_CANCEL).fetchSemanticsNode().size.height

        assertTrue(
            "the cancel button is $button px of a $screen px screen, wanted $MINIMUM_BUTTON_FRACTION",
            button >= screen * MINIMUM_BUTTON_FRACTION,
        )
    }

    @Test
    fun the_call_help_now_button_is_a_touch_target() {
        show(counting(remainingSeconds = 24))

        compose.onNodeWithTag(TAG_DISPATCH_NOW).assertHeightIsAtLeast(MINIMUM_TARGET_DP.dp)
    }

    @Test
    fun the_spoken_countdown_is_a_plural_and_not_a_number_in_a_sentence() {
        val resources = RuntimeEnvironment.getApplication().resources

        val one = resources.getQuantityString(R.plurals.countdown_announcement, 1, 5)
        val many = resources.getQuantityString(R.plurals.countdown_announcement, 5, 5)

        assertNotEquals("the announcement has no singular form: \"$one\"", one, many)
    }

    private fun liveRegionDescription(): String =
        compose.onNodeWithTag(TAG_LIVE_REGION)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .first()

    private companion object {
        const val MINIMUM_ALARM_SP = 72

        const val MINIMUM_BUTTON_FRACTION = 0.35f

        const val MINIMUM_TARGET_DP = 56
    }

    private fun counting(remainingSeconds: Int) = CountdownUiState(
        phase = CountdownPhase.COUNTING,
        incidentId = "incident-1",
        remainingSeconds = remainingSeconds,
        totalSeconds = 30,
    )

    private fun open() = CountdownUiState(
        phase = CountdownPhase.OPEN,
        incidentId = "incident-1",
        remainingSeconds = 0,
        totalSeconds = 30,
    )
}
