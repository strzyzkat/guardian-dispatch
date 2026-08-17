package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class PermissionFlowScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val asked = mutableListOf<PermissionStep>()
    private val finishedWith = mutableListOf<List<SetupGap>>()

    private fun show(state: PermissionFlowState) {
        compose.setContent {
            GuardianTheme {
                PermissionFlow(
                    state = state,
                    onAsk = { asked += it },
                    onFinished = { finishedWith += it },
                )
            }
        }
    }

    @Test
    fun `shows the first ask and asks the platform when Allow is tapped`() {
        show(PermissionFlowState(fakePermissionInspector()))

        compose.onNodeWithText("Let Guardian show you the alarm").assertIsDisplayed()

        compose.onNodeWithTag(TAG_ALLOW).performClick()

        assertEquals(listOf(PermissionStep.NOTIFICATIONS), asked)
        compose.onNodeWithText("Let Guardian show you the alarm").assertIsDisplayed()
    }

    @Test
    fun `skipping advances to the next ask`() {
        val state = PermissionFlowState(
            fakePermissionInspector(mapOf(PermissionStep.NOTIFICATIONS to PermissionOutcome.GRANTED)),
        )
        show(state)

        compose.onNodeWithText("Let Guardian tell walking from falling").assertIsDisplayed()

        compose.onNodeWithTag(TAG_SKIP).performClick()

        compose.onNodeWithText("Let your contacts find you").assertIsDisplayed()
        assertEquals(emptyList<PermissionStep>(), asked)
    }

    @Test
    fun `finishing reports the consequences Home is owed`() {
        val state = PermissionFlowState(
            fakePermissionInspector(
                PermissionStep.entries.associateWith { PermissionOutcome.GRANTED } -
                    PermissionStep.SEND_SMS,
            ),
        )
        show(state)

        compose.onNodeWithTag(TAG_SKIP).performClick()
        compose.waitForIdle()

        assertEquals(listOf(listOf(SetupGap.SMS_NEEDS_A_TAP)), finishedWith)
    }

    @Test
    fun `a platform that has already answered everything renders nothing and finishes`() {
        show(
            PermissionFlowState(
                fakePermissionInspector(PermissionStep.entries.associateWith { PermissionOutcome.GRANTED }),
            ),
        )

        compose.onNodeWithTag(TAG_PERMISSION_SCREEN).assertDoesNotExist()
        assertEquals(listOf(emptyList<SetupGap>()), finishedWith)
    }

    @Test
    fun `finishing happens once, however often the flow recomposes`() {
        val state = PermissionFlowState(
            fakePermissionInspector(PermissionStep.entries.associateWith { PermissionOutcome.GRANTED }),
        )
        val recompositions = mutableIntStateOf(0)
        compose.setContent {
            GuardianTheme {
                val tick = recompositions.intValue
                PermissionFlow(
                    state = state,
                    onAsk = { asked += it },
                    onFinished = { finishedWith += it + gapsForTick(tick) },
                )
            }
        }
        assertEquals(1, finishedWith.size)

        repeat(times = 3) {
            recompositions.intValue += 1
            compose.waitForIdle()
        }

        assertEquals("onFinished fired again on a recomposition", 1, finishedWith.size)
    }

    private fun gapsForTick(tick: Int): List<SetupGap> = if (tick < 0) listOf(SetupGap.MAY_BE_KILLED) else emptyList()
}
