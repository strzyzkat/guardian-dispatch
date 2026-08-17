package com.checkyoursenior.guardian

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.service.SetupStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingCompletionTest {
    private val setup = RecordingSetupStore()

    private val contacts = RecordingContactStore()

    private var finished = 0

    @Test
    fun `finishing writes the gaps before it writes that setup is done`() {
        val order = mutableListOf<String>()
        val watched = object : SetupStore by setup {
            override fun setGaps(value: List<SetupGap>): Boolean {
                order += "gaps"
                return setup.setGaps(value)
            }

            override fun setOnboarded(value: Boolean): Boolean {
                order += "onboarded"
                return setup.setOnboarded(value)
            }
        }

        finish(watched, listOf(SetupGap.MAY_BE_KILLED), earlierWritesSaved = true) { finished++ }

        assertEquals(listOf("gaps", "onboarded"), order)
        assertEquals(listOf(SetupGap.MAY_BE_KILLED), setup.gaps)
        assertTrue(setup.onboarded)
        assertEquals("and `:app` is told exactly once", 1, finished)
    }

    @Test
    fun `gaps the disk refused mean setup is not recorded as done`() {
        setup.writable = false

        finish(setup, listOf(SetupGap.MAY_BE_KILLED), earlierWritesSaved = true) { finished++ }

        assertFalse("Home must not show green for a refusal it cannot read", setup.onboarded)
        assertEquals("and the flow still hands control on", 1, finished)
    }

    @Test
    fun `an earlier write the disk refused also holds setup back`() {
        finish(setup, listOf(SetupGap.MAY_BE_KILLED), earlierWritesSaved = false) { finished++ }

        assertEquals(
            "the gaps are still written — they are what Home reads",
            listOf(SetupGap.MAY_BE_KILLED),
            setup.gaps,
        )
        assertFalse(setup.onboarded)
        assertEquals(1, finished)
    }

    @Test
    fun `finishing with no gaps is still finishing, and still writes the empty list`() {
        setup.gaps = listOf(SetupGap.MAY_BE_KILLED)

        finish(setup, emptyList(), earlierWritesSaved = true) { finished++ }

        assertTrue(setup.onboarded)
        assertEquals(emptyList<SetupGap>(), setup.gaps)
    }

    @Test
    fun `a fresh install has not been onboarded, so a launch reaches the flow`() {
        assertFalse(setup.onboarded)
    }

    @Test
    fun `a contacts table that will not open reads as nobody rather than throwing`() = runTest {
        contacts.failsToOpen = true

        assertEquals(emptyList<DispatchTarget>(), contacts.contactsOrEmpty())
    }

    @Test
    fun `a contacts table that opens reads as what is in it`() = runTest {
        val ala = DispatchTarget("ala", "Ala", DispatchChannel.SMS, "+48111222333")
        contacts.rows += ala

        assertEquals(listOf(ala), contacts.contactsOrEmpty())
    }
}
