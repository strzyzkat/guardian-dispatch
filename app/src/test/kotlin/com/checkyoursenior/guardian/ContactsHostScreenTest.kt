package com.checkyoursenior.guardian

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import com.checkyoursenior.guardian.model.contacts.contactIdFor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ContactsHostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val contacts = RecordingContactStore()
    private val verification = RecordingContactVerification()

    private fun show() {
        compose.setContent {
            ContactsHost(contacts = contacts, verification = verification, onDone = {})
        }
    }

    private fun given(vararg people: Pair<String, String>) {
        people.forEach { (name, number) ->
            contacts.rows += DispatchTarget(contactIdFor(number), name, DispatchChannel.SMS, number)
        }
    }

    @Test
    fun `the rows come from the store rather than from memory`() {
        given(ALA)

        show()
        compose.waitForIdle()

        compose.onNodeWithText("Ala").assertIsDisplayed()
        assertEquals(1, contacts.reads)
    }

    @Test
    fun `moving somebody down writes the order, not the direction`() {
        given(ALA, BASIA, CELINA)

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-down-${id(ALA)}").performClick()
        compose.waitForIdle()

        assertEquals(listOf(id(BASIA), id(ALA), id(CELINA)), contacts.rows.map { it.id })
    }

    @Test
    fun `correcting a name leaves one row, still verified`() {
        given(ALA)
        contacts.verified[id(ALA)] = VERIFIED_AT

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-edit-${id(ALA)}").performClick()
        compose.onNodeWithTag("contacts-name").performTextInput("Ola ")
        compose.onNodeWithTag("contacts-add").performClick()
        compose.waitForIdle()

        assertEquals(listOf(id(ALA)), contacts.rows.map { it.id })
        assertEquals("Ola Ala", contacts.rows.single().displayName)
        compose.onNodeWithText("Not tested yet").assertDoesNotExist()
    }

    @Test
    fun `correcting a number leaves no trace of the old one`() {
        given(ALA)
        contacts.verified[id(ALA)] = VERIFIED_AT

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-edit-${id(ALA)}").performClick()
        compose.onNodeWithTag("contacts-number").performTextInput("9")
        compose.onNodeWithTag("contacts-add").performClick()
        compose.waitForIdle()

        assertEquals(listOf("contact-9" + ALA.second.filter { it.isDigit() }), contacts.rows.map { it.id })
        compose.onNodeWithText("Not tested yet").assertIsDisplayed()
    }

    @Test
    fun `removing somebody leaves the screen showing what the store now holds`() {
        given(ALA, BASIA)

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-remove-${id(ALA)}").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Ala").assertDoesNotExist()
        compose.onNodeWithText("Basia").assertIsDisplayed()
    }

    @Test
    fun `the test message goes through the seam that also records it`() {
        given(ALA)

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-verify-${id(ALA)}").performClick()
        compose.waitForIdle()

        assertEquals(listOf(id(ALA)), verification.sent)
        assertEquals(emptyMap<String, Long>(), contacts.verified)
    }

    @Test
    fun `the row is read again once the message has gone`() {
        given(ALA)

        show()
        compose.waitForIdle()
        val before = contacts.reads
        compose.onNodeWithTag("contacts-verify-${id(ALA)}").performClick()
        compose.waitForIdle()

        assertEquals(before + 1, contacts.reads)
    }

    @Test
    fun `an outcome the person can act on reaches the row`() {
        given(ALA)
        verification.outcome = VerificationOutcome.NO_TELEPHONY

        show()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-verify-${id(ALA)}").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-notice-${id(ALA)}").assertIsDisplayed()
        compose.onNodeWithText("This phone cannot send text messages.").assertIsDisplayed()
    }

    @Test
    fun `a contacts table that will not open does not crash the screen`() {
        contacts.failsToOpen = true

        show()
        compose.waitForIdle()

        compose.onNodeWithText("Who to tell").assertIsDisplayed()
    }

    @Test
    fun `R20 a save that cannot be stored says so rather than taking the screen down`() {
        contacts.failsToWrite = true
        show()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-name").performTextInput("Ala")
        compose.onNodeWithTag("contacts-number").performTextInput("+48111222333")
        compose.onNodeWithTag("contacts-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Who to tell").assertIsDisplayed()
        compose.onNodeWithTag("contacts-write-failed").assertIsDisplayed()
    }

    @Test
    fun `R20 a delete that cannot be stored says so rather than taking the screen down`() {
        given(ALA)
        show()
        compose.waitForIdle()
        contacts.failsToWrite = true

        compose.onNodeWithTag("contacts-remove-${id(ALA)}").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-write-failed").assertIsDisplayed()
    }

    @Test
    fun `R20 a reorder that cannot be stored says so`() {
        given(ALA, BASIA)
        show()
        compose.waitForIdle()
        contacts.failsToWrite = true

        compose.onNodeWithTag("contacts-down-${id(ALA)}").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-write-failed").assertIsDisplayed()
    }

    @Test
    fun `R20 a save that lands clears the message the failed one left`() {
        given(ALA)
        show()
        compose.waitForIdle()
        contacts.failsToWrite = true
        compose.onNodeWithTag("contacts-remove-${id(ALA)}").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-write-failed").assertIsDisplayed()

        contacts.failsToWrite = false
        compose.onNodeWithTag("contacts-name").performTextInput("Basia")
        compose.onNodeWithTag("contacts-number").performTextInput("+48111222444")
        compose.onNodeWithTag("contacts-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-write-failed").assertDoesNotExist()
    }

    @Test
    fun `R26 sending a test message clears the message an earlier failed write left`() {
        given(ALA, BASIA)
        show()
        compose.waitForIdle()
        contacts.failsToWrite = true
        compose.onNodeWithTag("contacts-down-${id(ALA)}").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("contacts-write-failed").assertIsDisplayed()

        contacts.failsToWrite = false
        compose.onNodeWithTag("contacts-verify-${id(ALA)}").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-write-failed").assertDoesNotExist()
    }

    @Test
    fun `R20 a table that will not open says the list cannot be read, not that it is empty`() {
        contacts.failsToOpen = true
        show()
        compose.waitForIdle()

        compose.onNodeWithTag("contacts-name").performTextInput("Ala")
        compose.onNodeWithTag("contacts-number").performTextInput("+48111222333")
        compose.onNodeWithTag("contacts-add").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Who to tell").assertIsDisplayed()
        compose.onNodeWithTag("contacts-read-failed").assertIsDisplayed()
        compose.onNodeWithTag("contacts-empty").assertDoesNotExist()
    }

    private fun id(person: Pair<String, String>) = contactIdFor(person.second)

    private companion object {
        val ALA = "Ala" to "+48111222333"
        val BASIA = "Basia" to "+48111222444"
        val CELINA = "Celina" to "+48111222555"

        const val VERIFIED_AT = 1_753_705_920_000L
    }
}
