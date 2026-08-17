package com.checkyoursenior.guardian.feature.incidents

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import com.checkyoursenior.guardian.model.incident.FallFact
import com.checkyoursenior.guardian.model.incident.FallFactKind
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.service.DispatchAttemptSummary
import com.checkyoursenior.guardian.service.IncidentDetail
import com.checkyoursenior.guardian.service.IncidentSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class IncidentDetailScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val mapped = mutableListOf<GeoFix>()
    private var exported = 0
    private var back = 0

    private fun show(detail: IncidentDetail) {
        compose.setContent {
            GuardianTheme {
                IncidentDetailScreen(
                    detail = detail,
                    onShowOnMap = { mapped += it },
                    onExport = { exported++ },
                    onBack = { back++ },
                )
            }
        }
    }

    @Test
    fun `every fact is told apart from every other`() {
        var sentences = emptyList<String>()
        compose.setContent {
            GuardianTheme { sentences = FallFactKind.entries.map { stringResource(sentenceFor(it)) } }
        }
        compose.waitForIdle()

        assertEquals(
            "expected one sentence per fact, got $sentences",
            FallFactKind.entries.size,
            sentences.distinct().size,
        )
    }

    @Test
    fun `every kind renders as a finished sentence, placeholder and all`() {
        var sentences = emptyList<String>()
        compose.setContent {
            GuardianTheme {
                sentences = FallFactKind.entries.map { kind ->
                    sentence(FallFact(kind, if (kind.decimals == null) null else 1.5f))
                }
            }
        }
        compose.waitForIdle()

        sentences.forEach { assertTrue("\"$it\" still has a placeholder in it", !it.contains("%1")) }
    }

    @Test
    fun `the explanation is in words with the measurement in it`() {
        show(detail(story = listOf(FallFact(FallFactKind.FELL_A_DISTANCE, 1.12f))))

        compose.onNodeWithText("You went down about 1.12 metres.").assertIsDisplayed()
    }

    @Test
    fun `a whole-number fact is not rendered to two decimal places`() {
        show(detail(story = listOf(FallFact(FallFactKind.POSITION_CHANGED, 81f))))

        compose.onNodeWithText("Your position changed by about 81 degrees.").assertIsDisplayed()
    }

    @Test
    fun `a fall with nothing measurable about it says so rather than showing nothing`() {
        show(detail(story = emptyList()))

        compose.onNodeWithTag(TAG_NO_STORY).assertExists()
    }

    @Test
    fun `each attempt is named, with the reason as a sentence`() {
        show(
            detail(
                attempts = listOf(
                    attempt("Ala", succeeded = false, reason = DispatchReason.NO_NUMBER_SAVED),
                    attempt("Bogdan", succeeded = true, reason = DispatchReason.SENT),
                ),
            ),
        )

        compose.onNodeWithText("Ala has no number saved, so there was nothing to send to.").assertExists()
        compose.onNodeWithText("Bogdan was sent a message.").assertExists()
    }

    @Test
    fun `a contact reached on the second try says which try it was`() {
        show(
            detail(
                attempts = listOf(
                    attempt("Ala", succeeded = false, reason = DispatchReason.SEND_FAILED, number = 1),
                    attempt("Ala", succeeded = true, reason = DispatchReason.SENT, number = 2),
                ),
            ),
        )

        compose.onNodeWithText("This was try number 2.").assertExists()
    }

    @Test
    fun `an incident nobody was told about says so`() {
        show(detail(attempts = emptyList()))

        compose.onNodeWithTag(TAG_NO_ATTEMPTS).assertExists()
    }

    @Test
    fun `R24 attempts that could not be read do not read as nobody having been told`() {
        show(detail(attempts = emptyList(), attemptsUnavailable = true))

        compose.onNodeWithTag(TAG_ATTEMPTS_UNAVAILABLE).assertExists()
        compose.onNodeWithTag(TAG_NO_ATTEMPTS).assertDoesNotExist()
    }

    @Test
    fun `where they were is offered to a map, with the fix that was recorded`() {
        show(detail(location = FIX))

        compose.onNodeWithTag(TAG_MAP).performScrollTo().performClick()

        assertEquals(listOf(FIX), mapped)
    }

    @Test
    fun `an incident with no location offers no map`() {
        show(detail(location = null))

        compose.onNodeWithTag(TAG_MAP).assertDoesNotExist()
        compose.onNodeWithText("Your alert could not say where you were").assertExists()
    }

    @Test
    fun `a last-known fix is not presented as where they were`() {
        show(detail(location = FIX.copy(isStale = true)))

        compose.onNodeWithText("Guardian had you at 52.22970, 21.01220, give or take 12 metres.")
            .assertDoesNotExist()
        compose.onNodeWithText(
            "Guardian last knew you were near 52.22970, 21.01220, give or take 12 metres. " +
                "This is from before the fall, so it may be out of date.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a fresh fix makes no claim about being out of date`() {
        show(detail(location = FIX))

        compose.onNodeWithText("Guardian had you at 52.22970, 21.01220, give or take 12 metres.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `a last-known fix is still offered to a map`() {
        show(detail(location = FIX.copy(isStale = true)))

        compose.onNodeWithTag(TAG_MAP).performScrollTo().performClick()

        assertEquals(listOf(FIX.copy(isStale = true)), mapped)
    }

    @Test
    fun `the export is offered here, and reports once`() {
        show(detail())

        compose.onNodeWithTag(TAG_EXPORT).performScrollTo().performClick()

        assertEquals(1, exported)
    }

    @Test
    fun `the back button reports once`() {
        show(detail())

        compose.onNodeWithTag(TAG_DETAIL_BACK).performScrollTo().performClick()

        assertEquals(1, back)
    }

    private fun attempt(
        name: String,
        succeeded: Boolean,
        reason: DispatchReason,
        number: Int = 1,
    ) = DispatchAttemptSummary(name, succeeded, reason, number, DETECTED_AT)

    private fun detail(
        story: List<FallFact> = listOf(FallFact(FallFactKind.NOT_A_DROPPED_PHONE)),
        location: GeoFix? = null,
        attempts: List<DispatchAttemptSummary> = listOf(
            attempt("Ala", succeeded = true, reason = DispatchReason.SENT),
        ),
        attemptsUnavailable: Boolean = false,
    ) = IncidentDetail(
        summary = IncidentSummary(
            incidentId = "incident-1",
            outcome = IncidentOutcome.DISPATCHED,
            detectedAtEpochMillis = DETECTED_AT,
            hadLocation = location != null,
        ),
        impactEpochMillis = DETECTED_AT,
        batteryPercent = 64,
        story = story,
        location = location,
        attemptsUnavailable = attemptsUnavailable,
        attempts = attempts,
        tracePath = null,
    )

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
