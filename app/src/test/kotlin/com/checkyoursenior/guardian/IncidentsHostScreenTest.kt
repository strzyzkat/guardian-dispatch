package com.checkyoursenior.guardian

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.incident.FallFact
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.service.IncidentDetail
import com.checkyoursenior.guardian.service.IncidentHistoryPage
import com.checkyoursenior.guardian.service.IncidentJournal
import com.checkyoursenior.guardian.service.IncidentSummary
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class IncidentsHostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val journal = ScriptedJournal()
    private val exported = mutableListOf<String>()
    private var done = 0

    private fun show() {
        compose.setContent {
            GuardianTheme {
                IncidentsHost(
                    journal = journal,
                    onShowOnMap = {},
                    onExport = { exported += it },
                    onDone = { done++ },
                )
            }
        }
    }

    @Test
    fun `the list is what the journal answered`() {
        show()

        compose.onNodeWithTag("incidents-card-incident-1").assertIsDisplayed()
        compose.onNodeWithTag("incidents-card-incident-2").assertExists()
    }

    @Test
    fun `opening a row loads that incident and not another`() {
        show()

        compose.onNodeWithTag("incidents-card-incident-2").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf("incident-2"), journal.asked)
        compose.onNodeWithText("You went down about 1.12 metres.").assertExists()
    }

    @Test
    fun `the detail goes back to the list rather than out of the screen`() {
        show()

        compose.onNodeWithTag("incidents-card-incident-2").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("incident-detail-back").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("incidents").assertExists()
        assertEquals("going back is not finishing", 0, done)
    }

    @Test
    fun `R16 a journal that could not read the database reaches the screen as unavailable`() {
        journal.page = IncidentHistoryPage.Unavailable

        show()
        compose.waitForIdle()

        compose.onNodeWithTag("incidents-unavailable").assertIsDisplayed()
        compose.onNodeWithTag("incidents-empty").assertDoesNotExist()
    }

    @Test
    fun `R16 nothing is claimed about the history while the journal is still reading`() {
        journal.held = CompletableDeferred()

        show()
        compose.waitForIdle()

        compose.onNodeWithTag("incidents-empty").assertDoesNotExist()
        compose.onNodeWithTag("incidents-unavailable").assertDoesNotExist()

        journal.held?.complete(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag("incidents-card-incident-1").assertIsDisplayed()
    }

    @Test
    fun `a second tap while the first is still loading opens the second row`() {
        journal.heldDetail = CompletableDeferred()
        show()

        compose.onNodeWithTag("incidents-card-incident-1").performScrollTo().performClick()
        compose.onNodeWithTag("incidents-card-incident-2").performScrollTo().performClick()
        journal.heldDetail?.complete(Unit)
        compose.waitForIdle()

        compose.onNodeWithText("You went down about 1.12 metres.").assertExists()
        assertEquals("the cancelled read must not land after it", listOf("incident-2"), journal.answered)
    }

    @Test
    fun `R22 a row whose detail cannot be loaded reports it instead of doing nothing`() {
        journal.detailIsNull = true
        show()
        compose.waitForIdle()

        compose.onNodeWithTag("incidents-card-incident-2").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("incidents").assertExists()
        compose.onNodeWithTag("incidents-could-not-open").assertIsDisplayed()
    }

    @Test
    fun `the export names the incident being looked at`() {
        show()

        compose.onNodeWithTag("incidents-card-incident-2").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("incident-detail-export").performScrollTo().performClick()

        assertEquals(listOf("incident-2"), exported)
    }

    private class ScriptedJournal : IncidentJournal {
        val asked = mutableListOf<String>()

        var page = IncidentHistoryPage(listOf(summary("incident-1"), summary("incident-2")))

        var held: CompletableDeferred<Unit>? = null

        var heldDetail: CompletableDeferred<Unit>? = null

        override suspend fun newest(limit: Int): IncidentHistoryPage {
            held?.await()
            return page
        }

        val answered = mutableListOf<String>()

        var detailIsNull = false

        override suspend fun detail(incidentId: String): IncidentDetail? {
            asked += incidentId
            heldDetail?.await()
            answered += incidentId
            if (detailIsNull) return null
            return IncidentDetail(
                summary = summary(incidentId),
                impactEpochMillis = DETECTED_AT,
                batteryPercent = 64,
                story = listOf(
                    FallFact(
                        FallFactKind.FELL_A_DISTANCE,
                        if (incidentId == "incident-2") 1.12f else 9.99f,
                    ),
                ),
                location = FIX,
                attempts = emptyList(),
                tracePath = null,
            )
        }

        private fun summary(id: String) =
            IncidentSummary(id, IncidentOutcome.DISPATCHED, DETECTED_AT, hadLocation = true)
    }

    private companion object {
        const val DETECTED_AT = 1_753_705_920_000L

        val FIX = GeoFix(
            latitude = 52.2297,
            longitude = 21.0122,
            accuracyMetres = 12f,
            epochMillis = DETECTED_AT,
            provider = "fused",
        )
    }
}
