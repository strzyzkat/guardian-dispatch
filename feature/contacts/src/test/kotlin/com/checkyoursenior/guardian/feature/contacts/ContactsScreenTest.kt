package com.checkyoursenior.guardian.feature.contacts

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.contacts.VerificationOutcome
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ContactsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val savedReports = mutableListOf<Pair<SavedContact?, DispatchTarget>>()
    private val added get() = savedReports.map { it.second }
    private val removed = mutableListOf<SavedContact>()
    private val moved = mutableListOf<Pair<String, Int>>()
    private val verified = mutableListOf<SavedContact>()
    private var done = 0

    private fun show(
        contacts: List<SavedContact>,
        notice: VerificationNotice? = null,
        writeFailed: Boolean = false,
        readFailed: Boolean = false,
        staleContact: String? = null,
    ) {
        compose.setContent {
            GuardianTheme {
                ContactsScreen(
                    contacts = contacts,
                    notice = notice,
                    writeFailed = writeFailed,
                    readFailed = readFailed,
                    staleContact = staleContact,
                    onSave = { replacing, target -> savedReports += replacing to target },
                    onRemove = { removed += it },
                    onMove = { contact, by -> moved += contact.target.id to by },
                    onVerify = { verified += it },
                    onDone = { done++ },
                )
            }
        }
    }

    @Test
    fun `R20 a change that could not be stored is said out loud`() {
        show(listOf(saved("ala")), writeFailed = true)

        compose.onNodeWithTag(TAG_WRITE_FAILED).assertIsDisplayed()
    }

    @Test
    fun `R20 an unreadable list says so, and does not tell the person to add their first contact`() {
        show(emptyList(), writeFailed = true, readFailed = true)

        compose.onNodeWithTag(TAG_READ_FAILED).assertIsDisplayed()
        compose.onNodeWithTag(TAG_EMPTY).assertDoesNotExist()
        compose.onNodeWithTag(TAG_WRITE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `R20 an old number that could not be deleted is named, not reported as an unsaved change`() {
        show(listOf(saved("ala")), staleContact = "Ala")

        compose.onNodeWithTag(TAG_STALE_ROW).assertIsDisplayed()
        compose.onNodeWithTag(TAG_WRITE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `R20 a screen whose writes are landing says nothing about them`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(TAG_WRITE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `an empty list says so, rather than showing a bare form`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_EMPTY).assertIsDisplayed()
    }

    @Test
    fun `adding somebody reports a contact whose id is their number`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_NUMBER).performTextInput("+48 111 222 333")
        compose.onNodeWithTag(TAG_ADD).performClick()

        assertEquals(1, added.size)
        assertEquals("contact-48111222333", added.single().id)
        assertEquals("Ala", added.single().displayName)
    }

    @Test
    fun `nothing this screen builds can be a PHONE_CALL contact`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_NUMBER).performTextInput("+48111222333")
        compose.onNodeWithTag(TAG_ADD).performClick()

        assertEquals(DispatchChannel.SMS, added.single().channel)
    }

    @Test
    fun `a half-filled form cannot be submitted`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_ADD).assertIsNotEnabled()
        compose.onNodeWithTag(TAG_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_ADD).assertIsNotEnabled()
        compose.onNodeWithTag(TAG_NUMBER).performTextInput("+48111222333")
        compose.onNodeWithTag(TAG_ADD).assertIsEnabled()
    }

    @Test
    fun `the first contact cannot be moved up and the last cannot be moved down`() {
        show(listOf(saved("ala"), saved("basia"), saved("celina")))

        compose.onNodeWithTag(moveUpTag("ala")).assertDoesNotExist()
        compose.onNodeWithTag(moveDownTag("ala")).assertExists()
        compose.onNodeWithTag(moveUpTag("basia")).assertExists()
        compose.onNodeWithTag(moveDownTag("basia")).assertExists()
        compose.onNodeWithTag(moveUpTag("celina")).assertExists()
        compose.onNodeWithTag(moveDownTag("celina")).assertDoesNotExist()
    }

    @Test
    fun `the only contact has no move buttons`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(moveUpTag("ala")).assertDoesNotExist()
        compose.onNodeWithTag(moveDownTag("ala")).assertDoesNotExist()
    }

    @Test
    fun `moving somebody reports which way`() {
        show(listOf(saved("ala"), saved("basia")))

        compose.onNodeWithTag(moveDownTag("ala")).performClick()
        compose.onNodeWithTag(moveUpTag("basia")).performClick()

        assertEquals(listOf("ala" to 1, "basia" to -1), moved)
    }

    @Test
    fun `removing somebody reports that contact and not another`() {
        show(listOf(saved("ala"), saved("basia")))

        compose.onNodeWithTag(removeTag("basia")).performClick()

        assertEquals(listOf("basia"), removed.map { it.target.id })
    }

    @Test
    fun `a verified contact is not asked to be verified again`() {
        show(listOf(saved("ala"), saved("basia", verifiedAt = VERIFIED_AT)))

        compose.onNodeWithTag(verifyTag("ala")).assertExists()
        compose.onNodeWithTag(verifyTag("basia")).assertDoesNotExist()
    }

    @Test
    fun `asking to verify reports the contact`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(verifyTag("ala")).performClick()

        assertEquals(listOf("ala"), verified.map { it.target.id })
    }

    @Test
    fun `the row says whether it was tested, and never blames anybody for it`() {
        show(listOf(saved("ala"), saved("basia", verifiedAt = VERIFIED_AT)))

        compose.onNodeWithTag(verifiedTag("ala")).assertExists()
        compose.onNodeWithText("Not tested yet").assertIsDisplayed()
        compose.onNodeWithTag(verifiedTag("basia")).assertExists()
    }

    @Test
    fun `the done button reports once`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(TAG_DONE).performClick()

        assertEquals(1, done)
    }

    @Test
    fun `a send that could not go says so, on the row it was for`() {
        show(listOf(saved("ala"), saved("basia")), notice("ala", VerificationOutcome.NO_PERMISSION))

        compose.onNodeWithTag(noticeTag("ala")).assertIsDisplayed()
        compose.onNodeWithTag(noticeTag("basia")).assertDoesNotExist()
    }

    @Test
    fun `a send that went is confirmed even when the row still reads unverified`() {
        show(listOf(saved("ala")), notice("ala", VerificationOutcome.SENT))

        compose.onNodeWithTag(verifiedTag("ala")).assertIsDisplayed()
        compose.onNodeWithTag(noticeTag("ala")).assertIsDisplayed()
    }

    @Test
    fun `every outcome is told apart from every other`() {
        var sentences = emptyList<String>()
        compose.setContent {
            GuardianTheme {
                sentences = VerificationOutcome.entries.map { stringResource(sentenceFor(it)) }
            }
        }
        compose.waitForIdle()

        assertEquals(
            "expected one sentence per outcome, got $sentences",
            VerificationOutcome.entries.size,
            sentences.distinct().size,
        )
    }

    @Test
    fun `editing a row opens the form holding what that row holds`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(editTag("ala")).performClick()

        compose.onNodeWithTag(TAG_NAME).assertTextContains("Ala")
        compose.onNodeWithTag(TAG_NUMBER).assertTextContains("+4811122233")
    }

    @Test
    fun `saving an edit says which row it replaces`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(editTag("ala")).performClick()
        compose.onNodeWithTag(TAG_NAME).performTextInput("Ola ")
        compose.onNodeWithTag(TAG_ADD).performClick()

        assertEquals("ala", savedReports.single().first?.target?.id)
        assertEquals("Ola Ala", savedReports.single().second.displayName)
    }

    @Test
    fun `adding somebody replaces nobody`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_NAME).performTextInput("Ala")
        compose.onNodeWithTag(TAG_NUMBER).performTextInput("+48111222333")
        compose.onNodeWithTag(TAG_ADD).performClick()

        assertEquals(null, savedReports.single().first)
    }

    @Test
    fun `an edit that is thought better of changes nothing`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(editTag("ala")).performClick()
        compose.onNodeWithTag(TAG_CANCEL).performClick()

        compose.onNodeWithTag(TAG_CANCEL).assertDoesNotExist()
        compose.onNodeWithTag(TAG_ADD).assertIsNotEnabled()
        assertEquals(emptyList<Pair<SavedContact?, DispatchTarget>>(), savedReports)
    }

    @Test
    fun `the form goes back to adding once an edit is saved`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(editTag("ala")).performClick()
        compose.onNodeWithTag(TAG_ADD).performClick()

        compose.onNodeWithTag(TAG_CANCEL).assertDoesNotExist()
        compose.onNodeWithTag(TAG_ADD).assertIsNotEnabled()
    }

    @Test
    fun `the add form offers no way out of an edit that is not happening`() {
        show(listOf(saved("ala")))

        compose.onNodeWithTag(TAG_CANCEL).assertDoesNotExist()
    }

    @Test
    fun `the screen says what a test message is, while there is still one to send`() {
        show(listOf(saved("ala"), saved("basia", verifiedAt = VERIFIED_AT)))

        compose.onNodeWithTag(TAG_VERIFY_EXPLANATION).assertIsDisplayed()
    }

    @Test
    fun `the explanation goes once everybody has been tested`() {
        show(listOf(saved("ala", verifiedAt = VERIFIED_AT)))

        compose.onNodeWithTag(TAG_VERIFY_EXPLANATION).assertDoesNotExist()
    }

    private fun notice(contactId: String, outcome: VerificationOutcome) =
        VerificationNotice(contactId, outcome)

    private fun saved(id: String, verifiedAt: Long? = null) = SavedContact(
        DispatchTarget(id, id.replaceFirstChar { it.uppercase() }, DispatchChannel.SMS, "+4811122233"),
        verifiedAtEpochMillis = verifiedAt,
    )

    private companion object {
        const val VERIFIED_AT = 1_753_705_920_000L
    }
}
