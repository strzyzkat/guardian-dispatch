package com.checkyoursenior.guardian

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.feature.onboarding.PermissionInspector
import com.checkyoursenior.guardian.model.contacts.contactIdFor
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class OnboardingHostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val setup = RecordingSetupStore()
    private val sensitivity = RecordingSensitivitySettings()
    private val contacts = RecordingContactStore()

    private var finished = 0

    private fun show(inspector: PermissionInspector? = null) {
        compose.setContent {
            OnboardingHost(
                selfTest = SelfTest { SelfTestOutcome.Unavailable(SelfTestBlocker.NOT_MONITORING) },
                contacts = contacts,
                setup = setup,
                sensitivity = sensitivity,
                onFinished = { finished++ },
                inspector = inspector,
            )
        }
    }

    private val allGranted = object : PermissionInspector {
        override fun outcomeOf(step: PermissionStep) = PermissionOutcome.GRANTED
    }

    private fun walkToSensitivity() {
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.onNodeWithTag("onboarding-contact-name").performTextInput("Ala")
        compose.onNodeWithTag("onboarding-contact-number").performTextInput("555111222")
        compose.onNodeWithTag("onboarding-contact-add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("onboarding-next").performClick()
    }

    @Test
    fun `the flow is composed, and it opens on the welcome screen`() {
        show()

        compose.onNodeWithText("Guardian watches out for you").assertIsDisplayed()
    }

    @Test
    fun `the contacts already stored are read at composition`() {
        contacts.rows += DispatchTarget("ala", "Ala", DispatchChannel.SMS, "+48111222333")

        show()
        compose.waitForIdle()

        assertEquals(1, contacts.reads)
    }

    @Test
    fun `a contacts table that will not open does not take the first screen down with it`() {
        contacts.failsToOpen = true

        show()
        compose.waitForIdle()

        compose.onNodeWithText("Guardian watches out for you").assertIsDisplayed()
    }

    @Test
    fun `a contact the disk refused says so on the step that will not advance`() {
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        contacts.failsToWrite = true

        compose.onNodeWithTag("onboarding-contact-name").performTextInput("Ala")
        compose.onNodeWithTag("onboarding-contact-number").performTextInput("555111222")
        compose.onNodeWithTag("onboarding-contact-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding-contact-write-failed").assertIsDisplayed()
    }

    @Test
    fun `a contact list that could not be read says so rather than leaving a dead gate`() {
        contacts.failsToOpen = true
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding-contact-read-failed").assertIsDisplayed()
        compose.onNodeWithTag("onboarding-contact-write-failed").assertDoesNotExist()
    }

    @Test
    fun `a contact the disk refused to remove says so too`() {
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.onNodeWithTag("onboarding-contact-name").performTextInput("Ala")
        compose.onNodeWithTag("onboarding-contact-number").performTextInput("555111222")
        compose.onNodeWithTag("onboarding-contact-add").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ala").assertIsDisplayed()

        contacts.failsToWrite = true
        compose.onNodeWithTag("onboarding-contact-remove-${contactIdFor("555111222")}").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding-contact-write-failed").assertIsDisplayed()
        compose.onNodeWithText("Ala").assertIsDisplayed()
    }

    @Test
    fun `a contact removed on the step really goes`() {
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.onNodeWithTag("onboarding-contact-name").performTextInput("Ala")
        compose.onNodeWithTag("onboarding-contact-number").performTextInput("555111222")
        compose.onNodeWithTag("onboarding-contact-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding-contact-remove-${contactIdFor("555111222")}").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Ala").assertDoesNotExist()
        compose.onNodeWithTag("onboarding-contact-write-failed").assertDoesNotExist()
    }

    @Test
    fun `a contact that reached the disk says nothing about the disk`() {
        show(allGranted)
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }

        compose.onNodeWithTag("onboarding-contact-name").performTextInput("Ala")
        compose.onNodeWithTag("onboarding-contact-number").performTextInput("555111222")
        compose.onNodeWithTag("onboarding-contact-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding-contact-write-failed").assertDoesNotExist()
    }

    @Test
    fun `a sensitivity the disk refused stops setup being recorded as done`() {
        sensitivity.writable = false

        walkToSensitivity()
        compose.onNodeWithTag("onboarding-profile-FRAIL").performClick()
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.waitForIdle()

        assertEquals("the flow still hands control on", 1, finished)
        assertEquals(SensitivityProfile.FRAIL, sensitivity.profile)
        assertFalse("flag may not outrun the setup it stands for", setup.onboarded)
    }

    @Test
    fun `a flow whose writes reached disk does record that setup is done`() {
        walkToSensitivity()
        compose.onNodeWithTag("onboarding-profile-FRAIL").performClick()
        repeat(times = 2) { compose.onNodeWithTag("onboarding-next").performClick() }
        compose.waitForIdle()

        assertTrue(setup.onboarded)
    }
}
