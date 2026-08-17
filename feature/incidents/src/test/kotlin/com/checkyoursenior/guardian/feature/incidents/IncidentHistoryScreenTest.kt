package com.checkyoursenior.guardian.feature.incidents

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.service.IncidentHistoryPage
import com.checkyoursenior.guardian.service.IncidentSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class IncidentHistoryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private var done = 0

    private fun show(incidents: List<IncidentSummary>) = showPage(IncidentHistoryPage(incidents))

    private fun showPage(page: IncidentHistoryPage?, unopenable: String? = null) {
        compose.setContent {
            GuardianTheme {
                IncidentHistoryScreen(
                    history = page,
                    unopenable = unopenable,
                    onOpen = { opened += it.incidentId },
                    onDone = { done++ },
                )
            }
        }
    }

    @Test
    fun `a history with nothing in it says so, kindly`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_EMPTY).assertIsDisplayed()
    }

    @Test
    fun `R16 a history that could not be read does not say nothing has happened`() {
        showPage(IncidentHistoryPage.Unavailable)

        compose.onNodeWithTag(TAG_UNAVAILABLE).assertIsDisplayed()
        compose.onNodeWithTag(TAG_EMPTY).assertDoesNotExist()
    }

    @Test
    fun `R16 a history that could not be read still offers the way out of it`() {
        showPage(IncidentHistoryPage.Unavailable)

        compose.onNodeWithTag(TAG_DONE).performScrollTo().performClick()

        assertEquals(1, done)
    }

    @Test
    fun `R16 a history nobody has answered yet claims nothing about it`() {
        showPage(null)

        compose.onNodeWithTag(TAG_EMPTY).assertDoesNotExist()
        compose.onNodeWithTag(TAG_UNAVAILABLE).assertDoesNotExist()
        compose.onNodeWithTag(TAG_DONE).assertExists()
    }

    @Test
    fun `R16 rows this build cannot describe are counted on the screen`() {
        showPage(IncidentHistoryPage(listOf(summary("incident-1")), unreadableRows = 2))

        compose.onNodeWithTag(TAG_UNREADABLE).assertIsDisplayed()
        compose.onNodeWithText("2 more things happened that this version of Guardian cannot show you.")
            .assertIsDisplayed()
    }

    @Test
    fun `R16 one unreadable row reads as a sentence rather than a count`() {
        showPage(IncidentHistoryPage(listOf(summary("incident-1")), unreadableRows = 1))

        compose.onNodeWithText("One more thing happened that this version of Guardian cannot show you.")
            .assertIsDisplayed()
    }

    @Test
    fun `R22 a row that could not be opened says so`() {
        showPage(IncidentHistoryPage(listOf(summary("incident-1"))), unopenable = "incident-1")

        compose.onNodeWithTag(TAG_COULD_NOT_OPEN).assertIsDisplayed()
    }

    @Test
    fun `R22 a list whose rows open says nothing about opening them`() {
        show(listOf(summary("incident-1")))

        compose.onNodeWithTag(TAG_COULD_NOT_OPEN).assertDoesNotExist()
    }

    @Test
    fun `R16 a complete list says nothing about missing rows`() {
        show(listOf(summary("incident-1")))

        compose.onNodeWithTag(TAG_UNREADABLE).assertDoesNotExist()
    }

    @Test
    fun `the chip says what happened to the person, not what the system did`() {
        show(listOf(summary("incident-1", IncidentOutcome.DISPATCHED)))

        compose.onNodeWithText("Your contacts were told").assertIsDisplayed()
    }

    @Test
    fun `tapping an incident opens that one and not another`() {
        show(listOf(summary("incident-1"), summary("incident-2")))

        compose.onNodeWithTag(cardTag("incident-2")).performScrollTo().performClick()

        assertEquals(listOf("incident-2"), opened)
    }

    @Test
    fun `every incident in the list is shown`() {
        show(listOf(summary("incident-1"), summary("incident-2"), summary("incident-3")))

        listOf("incident-1", "incident-2", "incident-3").forEach {
            compose.onNodeWithTag(cardTag(it)).assertExists()
        }
    }

    @Test
    fun `whether the alert could say where they were is on the row`() {
        show(listOf(summary("incident-1", hadLocation = false)))

        compose.onNodeWithText("Your alert could not say where you were").assertIsDisplayed()
    }

    @Test
    fun `every outcome is told apart from every other`() {
        var chips = emptyList<String>()
        compose.setContent {
            GuardianTheme { chips = IncidentOutcome.entries.map { stringResource(chipFor(it)) } }
        }
        compose.waitForIdle()

        assertEquals(
            "expected one chip per outcome, got $chips",
            IncidentOutcome.entries.size,
            chips.distinct().size,
        )
    }

    @Test
    fun `every dispatch reason is told apart from every other`() {
        var sentences = emptyList<String>()
        compose.setContent {
            GuardianTheme {
                sentences = DispatchReason.entries.map { stringResource(sentenceFor(it), "Ala") }
            }
        }
        compose.waitForIdle()

        assertEquals(
            "expected one sentence per reason, got $sentences",
            DispatchReason.entries.size,
            sentences.distinct().size,
        )
    }

    @Test
    fun `no reason says error, failed or blames the reader`() {
        var sentences = emptyList<String>()
        compose.setContent {
            GuardianTheme {
                sentences = DispatchReason.entries.map { stringResource(sentenceFor(it), "Ala") }
            }
        }
        compose.waitForIdle()

        sentences.forEach { sentence ->
            listOf("error", "failed", "invalid", "null").forEach { jargon ->
                assert(!sentence.lowercase().contains(jargon)) { "\"$sentence\" contains \"$jargon\"" }
            }
        }
    }

    @Test
    fun `the done button reports once`() {
        show(listOf(summary("incident-1")))

        compose.onNodeWithTag(TAG_DONE).performScrollTo().performClick()

        assertEquals(1, done)
    }

    private fun summary(
        id: String,
        outcome: IncidentOutcome = IncidentOutcome.DISPATCHED,
        hadLocation: Boolean = true,
    ) = IncidentSummary(id, outcome, DETECTED_AT, hadLocation)

    private companion object {
        const val DETECTED_AT = 1_753_705_920_000L
    }

    @Test
    fun `the list can be narrowed to one outcome`() {
        show(
            listOf(
                summary("a", IncidentOutcome.DISPATCHED),
                summary("b", IncidentOutcome.CANCELLED),
            ),
        )

        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).performScrollTo().performClick()

        compose.onNodeWithTag(cardTag("a")).assertExists()
        compose.onNodeWithTag(cardTag("b")).assertDoesNotExist()
    }

    @Test
    fun `the default is everything, so opening the screen hides nothing`() {
        show(
            listOf(
                summary("a", IncidentOutcome.DISPATCHED),
                summary("b", IncidentOutcome.CANCELLED),
                summary("c", IncidentOutcome.REFUSED),
            ),
        )

        compose.onNodeWithTag(cardTag("a")).assertExists()
        compose.onNodeWithTag(cardTag("b")).assertExists()
        compose.onNodeWithTag(cardTag("c")).assertExists()
    }

    @Test
    fun `going back to everything restores the rest`() {
        show(listOf(summary("a", IncidentOutcome.DISPATCHED), summary("b", IncidentOutcome.CANCELLED)))

        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).performScrollTo().performClick()
        compose.onNodeWithTag(filterTag(IncidentFilter.ALL)).performScrollTo().performClick()

        compose.onNodeWithTag(cardTag("b")).assertExists()
    }

    @Test
    fun `a filter that matches nothing says so in different words from an empty history`() {
        show(listOf(summary("a", IncidentOutcome.DISPATCHED), summary("b", IncidentOutcome.CANCELLED)))

        compose.onNodeWithTag(filterTag(IncidentFilter.FALSE_ALARM)).performScrollTo().performClick()

        compose.onNodeWithTag(TAG_NONE_MATCHING).performScrollTo().assertExists()
        compose.onNodeWithTag(TAG_EMPTY).assertDoesNotExist()
    }

    @Test
    fun `an empty history offers no filter to apply to it`() {
        show(emptyList())

        compose.onNodeWithTag(TAG_EMPTY).assertExists()
        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).assertDoesNotExist()
    }

    @Test
    fun `a history of one kind of outcome offers no filter`() {
        show(listOf(summary("a", IncidentOutcome.DISPATCHED), summary("b", IncidentOutcome.DISPATCHED)))

        compose.onNodeWithTag(cardTag("a")).assertExists()
        compose.onNodeWithTag(filterTag(IncidentFilter.ALL)).assertDoesNotExist()
    }

    @Test
    fun `a second kind of outcome brings the filter back`() {
        show(listOf(summary("a", IncidentOutcome.DISPATCHED), summary("b", IncidentOutcome.CANCELLED)))

        compose.onNodeWithTag(filterTag(IncidentFilter.ALL)).performScrollTo().assertExists()
    }

    @Test
    fun `exactly one filter row is marked as chosen`() {
        show(listOf(summary("a", IncidentOutcome.DISPATCHED), summary("b", IncidentOutcome.CANCELLED)))

        compose.onNodeWithTag(filterTag(IncidentFilter.ALL)).performScrollTo().assertIsSelected()
        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).performScrollTo().assertIsNotSelected()

        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).performClick()

        compose.onNodeWithTag(filterTag(IncidentFilter.TOLD)).performScrollTo().assertIsSelected()
        compose.onNodeWithTag(filterTag(IncidentFilter.ALL)).performScrollTo().assertIsNotSelected()
    }
}
