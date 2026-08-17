package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class OnboardingContactsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val contacts = mutableStateListOf<DispatchTarget>()
    private var picked = 0
    private var next = 0

    private fun show(notice: ContactStepNotice = ContactStepNotice.NONE) {
        compose.setContent {
            GuardianTheme {
                OnboardingContactsScreen(
                    contacts = contacts,
                    notice = notice,
                    onAdd = { contacts += it },
                    onRemove = { contacts -= it },
                    onPickFromPhone = { picked++ },
                    onNext = { next++ },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun `R25 a contact that could not be saved says so rather than leaving a dead gate`() {
        show(ContactStepNotice.WRITE_FAILED)

        compose.onNodeWithTag(TAG_CONTACT_WRITE_FAILED).assertIsDisplayed()
    }

    @Test
    fun `R41 a contact list that could not be read says so rather than reading as nobody`() {
        show(ContactStepNotice.READ_FAILED)

        compose.onNodeWithTag(TAG_CONTACT_READ_FAILED).assertIsDisplayed()
    }

    @Test
    fun `R41 a read failure is what a person is told, not a save failure`() {
        show(ContactStepNotice.READ_FAILED)

        compose.onNodeWithTag(TAG_CONTACT_READ_FAILED).assertIsDisplayed()
        compose.onNodeWithTag(TAG_CONTACT_WRITE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `R25 a step whose writes are landing says nothing about them`() {
        show()

        compose.onNodeWithTag(TAG_CONTACT_WRITE_FAILED).assertDoesNotExist()
        compose.onNodeWithTag(TAG_CONTACT_READ_FAILED).assertDoesNotExist()
    }

    @Test
    fun `an empty list cannot continue, and says why`() {
        show()

        compose.onNodeWithTag(TAG_NEXT).assertIsNotEnabled()
        compose.onNodeWithTag(TAG_GATE_HINT).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian needs at least one person to tell. Add someone above to carry on.",
        ).assertIsDisplayed()

        compose.onNodeWithTag(TAG_NEXT).performClick()

        assertEquals(0, next)
    }

    @Test
    fun `adding one person opens the gate`() {
        show()

        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("+48555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()

        assertEquals(1, contacts.size)
        compose.onNodeWithTag(TAG_NEXT).assertIsEnabled()
        compose.onNodeWithTag(TAG_GATE_HINT).assertDoesNotExist()
        compose.onNodeWithText("Ala").assertIsDisplayed()
        compose.onNodeWithText("+48555111222").assertIsDisplayed()
    }

    @Test
    fun `a contact needs both a name and a number before it can be added`() {
        show()

        compose.onNodeWithTag(TAG_CONTACT_ADD).assertIsNotEnabled()

        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_ADD).assertIsNotEnabled()

        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).assertIsEnabled()
    }

    @Test
    fun `the form empties after an add, so the next person starts clean`() {
        show()
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()

        compose.onNodeWithTag(TAG_CONTACT_ADD).assertIsNotEnabled()
    }

    @Test
    fun `a person added by mistake can be taken out again`() {
        show()
        compose.onNodeWithTag(TAG_CONTACT_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_CONTACT_NUMBER).performTextInput("555111222")
        compose.onNodeWithTag(TAG_CONTACT_ADD).performClick()
        val added = contacts.single()

        compose.onNodeWithTag(contactRemoveTag(added.id)).performClick()

        assertTrue(contacts.isEmpty())
        compose.onNodeWithTag(TAG_NEXT).assertIsNotEnabled()
    }

    @Test
    fun `the phone's own picker is offered as well as typing`() {
        show()

        compose.onNodeWithTag(TAG_CONTACT_PICK).performClick()

        assertEquals(1, picked)
    }

    @Test
    fun `a contact this screen makes is a text message, never a call`() {
        val contact = newContact("Ala", "+48 555 111 222", existing = 0)

        assertEquals(DispatchChannel.SMS, contact.channel)
        assertEquals("Ala", contact.displayName)
        assertEquals("+48 555 111 222", contact.address)
    }

    @Test
    fun `the same number written two ways is the same contact`() {
        assertEquals(
            newContact("Ala", "+48 555 111 222", existing = 0).id,
            newContact("Ala K", "+48555111222", existing = 1).id,
        )
    }

    @Test
    fun `every control on this screen clears 56 dp`() {
        show()

        listOf(TAG_CONTACT_ADD, TAG_CONTACT_PICK, TAG_NEXT).forEach { tag ->
            compose.onNodeWithTag(tag).assertHeightIsAtLeast(GuardianDimens.MinTouchTarget)
        }
    }
}
