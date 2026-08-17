package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class OnboardingFlowScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val contacts = mutableStateListOf<DispatchTarget>()
    private val sensitivity = mutableStateOf(SensitivityProfile.BALANCED)
    private val finishedWith = mutableListOf<List<SetupGap>>()
    private var previewed = 0

    private fun show(
        permissions: PermissionFlowState = PermissionFlowState(everythingGranted()),
        selfTest: SelfTest = SelfTest {
            previewed++
            SelfTestOutcome.Completed("Guardian: Ala may have fallen.")
        },
    ) {
        val state = OnboardingState(permissions) { contacts.size }
        compose.setContent {
            GuardianTheme {
                OnboardingFlow(
                    state = state,
                    permissions = permissions,
                    contacts = contacts,
                    contactNotice = ContactStepNotice.NONE,
                    sensitivity = sensitivity.value,
                    selfTest = selfTest,
                    actions = OnboardingActions(
                        onAskPermission = {},
                        onAddContact = { contacts += it },
                        onRemoveContact = { contacts -= it },
                        onPickContactFromPhone = {},
                        onSensitivityChosen = { sensitivity.value = it },
                        onFinished = { finishedWith += it },
                    ),
                )
            }
        }
    }

    private fun everythingGranted() =
        fakePermissionInspector(PermissionStep.entries.associateWith { PermissionOutcome.GRANTED })

    @Test
    fun `walks welcome to done, and hands over the consequences at the end`() {
        show()

        compose.onNodeWithText("Guardian watches out for you").assertIsDisplayed()
        compose.onNodeWithTag(TAG_NEXT).performClick()

        compose.onNodeWithText("How it works").assertIsDisplayed()
        compose.onNodeWithTag(TAG_NEXT).performClick()

        compose.onNodeWithText("Who should Guardian tell?").assertIsDisplayed()

        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        compose.onNodeWithTag(TAG_NEXT).performClick()

        compose.onNodeWithText("How careful should Guardian be?").assertIsDisplayed()
        compose.onNodeWithTag(TAG_NEXT).performClick()

        compose.onNodeWithText("Let's make sure it works").assertIsDisplayed()
        compose.onNodeWithTag(TAG_NEXT).performClick()
        compose.waitForIdle()

        assertEquals(listOf(emptyList<SetupGap>()), finishedWith)
    }

    @Test
    fun `the walk stops at contacts until somebody is added`() {
        show()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithText("Who should Guardian tell?").assertIsDisplayed()

        compose.onNodeWithTag(TAG_NEXT).performClick()

        compose.onNodeWithText("Who should Guardian tell?").assertIsDisplayed()
        assertEquals(emptyList<List<SetupGap>>(), finishedWith)
    }

    @Test
    fun `consequences survive the rest of the flow`() {
        val permissions = PermissionFlowState(
            fakePermissionInspector(
                PermissionStep.entries.associateWith { PermissionOutcome.GRANTED } -
                    PermissionStep.SEND_SMS,
            ),
        )
        show(permissions)
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SKIP).performClick()

        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 3) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.waitForIdle()

        assertEquals(listOf(listOf(SetupGap.SMS_NEEDS_A_TAP)), finishedWith)
    }

    @Test
    fun `the self-test shows the message that was not sent`() {
        show()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        assertEquals(1, previewed)
        compose.onNodeWithText("If you had not tapped, we would have sent this:").assertIsDisplayed()
        compose.onNodeWithText("Guardian: Ala may have fallen.").assertIsDisplayed()
        compose.onNodeWithText("Guardian is ready").assertIsDisplayed()
    }

    @Test
    fun `a drill whose time was not saved still shows the preview, and says so`() {
        show(selfTest = { SelfTestOutcome.Completed("Guardian: Ala may have fallen.", checkTimeSaved = false) })
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(TAG_SELFTEST_PREVIEW).assertIsDisplayed()
        compose.onNodeWithTag(TAG_SELFTEST_TIME_NOT_SAVED).assertIsDisplayed()
        compose.onNodeWithTag(TAG_SELFTEST_BLOCKED).assertDoesNotExist()
    }

    @Test
    fun `a drill whose time was saved says nothing about it`() {
        show()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(TAG_SELFTEST_TIME_NOT_SAVED).assertDoesNotExist()
    }

    @Test
    fun `a test that cannot run says so rather than showing nothing`() {
        show(selfTest = { SelfTestOutcome.Unavailable(SelfTestBlocker.NOT_MONITORING) })
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(TAG_SELFTEST_BLOCKED).assertIsDisplayed()
        compose.onNodeWithTag(TAG_SELFTEST_PREVIEW).assertDoesNotExist()
    }

    @Test
    fun `R27 a drill refused by an unreadable table does not send the person back to add a contact`() {
        show(selfTest = { SelfTestOutcome.Unavailable(SelfTestBlocker.CONTACTS_UNREADABLE) })
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to send a test message to.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian has nobody to send a test message to. Go back and add an emergency contact.",
        ).assertDoesNotExist()
    }

    @Test
    fun `R27 a drill refused by an empty contact list is still sent back to add one`() {
        show(selfTest = { SelfTestOutcome.Unavailable(SelfTestBlocker.NO_CONTACTS) })
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }

        compose.onNodeWithTag(TAG_SELFTEST_RUN).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(
            "Guardian has nobody to send a test message to. Go back and add an emergency contact.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to send a test message to.",
        ).assertDoesNotExist()
    }

    @Test
    fun `going back walks the flow rather than leaving it`() {
        show()
        repeat(times = 2) { compose.onNodeWithTag(TAG_NEXT).performClick() }
        compose.onNodeWithText("Who should Guardian tell?").assertIsDisplayed()

        compose.onNodeWithTag(TAG_BACK).performClick()

        compose.onNodeWithText("Who should Guardian tell?").assertIsDisplayed()
    }
}
