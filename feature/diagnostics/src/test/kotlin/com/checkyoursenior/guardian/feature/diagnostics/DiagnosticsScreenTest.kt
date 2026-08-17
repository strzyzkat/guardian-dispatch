package com.checkyoursenior.guardian.feature.diagnostics

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import com.checkyoursenior.guardian.service.ComponentFailure
import com.checkyoursenior.guardian.service.DiagnosticsSnapshot
import com.checkyoursenior.guardian.service.PowerSnapshot
import com.checkyoursenior.guardian.service.RefusedFallSummary
import com.checkyoursenior.guardian.service.RejectionSummary
import com.checkyoursenior.guardian.service.SensingHealth
import com.checkyoursenior.guardian.service.SensitivityStatus
import com.checkyoursenior.guardian.service.SensorHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class DiagnosticsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var done = 0

    private fun show(snapshot: DiagnosticsSnapshot) {
        compose.setContent {
            GuardianTheme { DiagnosticsScreen(snapshot = snapshot, onDone = { done++ }) }
        }
    }

    @Test
    fun `a Guardian that is not running says so before anything else`() {
        show(DiagnosticsSnapshot())

        compose.onNodeWithTag(TAG_NOT_RUNNING).assertExists()
        compose.onNodeWithTag(TAG_SAMPLES).assertDoesNotExist()
    }

    @Test
    fun `a running Guardian says so and shows the counters`() {
        show(running())

        compose.onNodeWithTag(TAG_RUNNING).assertExists()
        compose.onNodeWithTag(TAG_SAMPLES).assertExists()
    }

    @Test
    fun `an unmeasured rate is a dash, not nought hertz`() {
        show(running(sensors = listOf(sensor(SensorChannel.ACCELEROMETER, achieved = Float.NaN))))

        val achieved = compose.onNodeWithTag(sensorTag("ACCELEROMETER")).fetchText().substringAfter(": ")

        assertTrue("expected a dash, got \"$achieved\"", achieved.startsWith(NOT_MEASURED))
    }

    @Test
    fun `a counter nobody is measuring is a dash, not zero`() {
        show(running(power = power().copy(batchDeliveries = null, minBatchSize = null)))

        assertEquals(NOT_MEASURED, compose.onNodeWithTag(TAG_BATCHES).fetchText().substringAfter(": "))
        assertEquals(NOT_MEASURED, compose.onNodeWithTag(TAG_BATCH_SIZE).fetchText().substringAfter(": "))
    }

    @Test
    fun `a half-measured batch triple is not shown as a mean on its own`() {
        show(running(power = power().copy(maxBatchSize = null)))

        assertEquals(NOT_MEASURED, compose.onNodeWithTag(TAG_BATCH_SIZE).fetchText().substringAfter(": "))
    }

    @Test
    fun `what the sensor stack did to the stream is on the screen`() {
        show(running())

        fun row(tag: String) = compose.onNodeWithTag(tag).fetchText().substringAfter(": ")

        assertTrue("delivered beside processed: \"${row(TAG_DELIVERED)}\"", row(TAG_DELIVERED) == "1,002 / 1,000")
        assertEquals("17", row(TAG_OUT_OF_ORDER))
        assertEquals("3", row(TAG_CLOCK_RESYNCS))
        assertEquals("+4 ms", row(TAG_CLOCK_OFFSET))
        assertEquals("62 ms / 210 ms", row(TAG_ESCALATION_LATENCY))
        assertEquals("11 / 2", row(TAG_ESCALATIONS))
    }

    @Test
    fun `a phone with no FIFO says batching is off rather than omitting the row`() {
        show(running(sensing = sensing().copy(batchingEnabled = false)))

        assertEquals("no", compose.onNodeWithTag(TAG_BATCHING).fetchText().substringAfter(": "))
    }

    @Test
    fun `an escalation nobody has measured is a dash, not nought milliseconds`() {
        show(running(sensing = sensing().copy(lastEscalationLatencyNanos = -1L, p95EscalationLatencyNanos = -1L)))

        assertEquals(
            "$NOT_MEASURED / $NOT_MEASURED",
            compose.onNodeWithTag(TAG_ESCALATION_LATENCY).fetchText().substringAfter(": "),
        )
    }

    @Test
    fun `a stream nobody is measuring has no section rather than a section of noughts`() {
        show(running(sensing = null))

        compose.onNodeWithTag(TAG_OUT_OF_ORDER).assertDoesNotExist()
        compose.onNodeWithTag(TAG_BATCHING).assertDoesNotExist()
    }

    @Test
    fun `a sensor clock ahead of the system clock is a negative offset, not a dash`() {
        show(running(sensing = sensing().copy(clockOffsetNanos = -4_000_000L)))

        assertEquals("-4 ms", compose.onNodeWithTag(TAG_CLOCK_OFFSET).fetchText().substringAfter(": "))
    }

    @Test
    fun `a sub-millisecond negative offset does not round to a positive one`() {
        show(running(sensing = sensing().copy(clockOffsetNanos = -400_000L)))

        assertEquals("-0 ms", compose.onNodeWithTag(TAG_CLOCK_OFFSET).fetchText().substringAfter(": "))
    }

    @Test
    fun `a clock offset nobody has measured is a dash`() {
        show(running(sensing = sensing().copy(clockOffsetNanos = null)))

        assertEquals(NOT_MEASURED, compose.onNodeWithTag(TAG_CLOCK_OFFSET).fetchText().substringAfter(": "))
    }

    @Test
    fun `a positive clock offset is signed rather than bare`() {
        show(running(sensing = sensing().copy(clockOffsetNanos = 4_000_000L)))

        assertEquals("+4 ms", compose.onNodeWithTag(TAG_CLOCK_OFFSET).fetchText().substringAfter(": "))
    }

    @Test
    fun `the engine's own last sentence reaches the screen`() {
        val reason = "ACCELEROMETER: 50 % of the last 4000 samples arrived out of order, limit 10 %"
        show(running(diagnostic = reason))

        assertEquals(reason, compose.onNodeWithTag(TAG_LAST_REPORT).fetchText())
    }

    @Test
    fun `a phone with nothing to report has no last-report section`() {
        show(running(diagnostic = null))

        compose.onNodeWithTag(TAG_LAST_REPORT).assertDoesNotExist()
    }

    @Test
    fun `a confirmed fall that no countdown served has its own row`() {
        show(running(refusedFalls = listOf(refusal(hasVerdict = true))))

        val value = compose.onNodeWithTag(refusedTag(0)).fetchText().substringAfter(": ")
        assertTrue("expected the reason and the live incident, got \"$value\"", value.startsWith("COUNTDOWN_LIVE"))
        assertTrue("the live incident must be named, got \"$value\"", "fall-1" in value)
    }

    @Test
    fun `several refused falls are several rows, in the documented order`() {
        show(
            running(
                refusedFalls = listOf(
                    refusal(hasVerdict = true).copy(incidentId = "fall-2"),
                    refusal(hasVerdict = true).copy(incidentId = "fall-3"),
                ),
            ),
        )

        assertTrue("fall-2" in compose.onNodeWithTag(refusedTag(0)).fetchText())
        assertTrue("fall-3" in compose.onNodeWithTag(refusedTag(1)).fetchText())
    }

    @Test
    fun `a refusal whose verdict was lost says so on the row`() {
        show(running(refusedFalls = listOf(refusal(hasVerdict = false))))

        val value = compose.onNodeWithTag(refusedTag(0)).fetchText().substringAfter(": ")
        assertTrue("expected the missing verdict to be named, got \"$value\"", "verdict" in value)
    }

    @Test
    fun `a database that will not open is not an empty refusal list`() {
        show(running(refusedFalls = emptyList(), refusedFallsUnavailable = true))

        compose.onNodeWithTag(TAG_REFUSED_UNAVAILABLE).assertExists()
        compose.onNodeWithTag(TAG_REFUSED_NONE).assertDoesNotExist()
    }

    @Test
    fun `an unreadable database still shows the refusals that exist nowhere else`() {
        show(
            running(
                refusedFalls = listOf(refusal(hasVerdict = false)),
                refusedFallsUnavailable = true,
            ),
        )

        compose.onNodeWithTag(TAG_REFUSED_UNAVAILABLE).assertExists()
        compose.onNodeWithTag(refusedTag(0)).assertExists()
        compose.onNodeWithTag(TAG_REFUSED_NONE).assertDoesNotExist()
    }

    @Test
    fun `a phone where every confirmed fall was served says so`() {
        show(running(refusedFalls = emptyList()))

        compose.onNodeWithTag(TAG_REFUSED_NONE).assertExists()
    }

    @Test
    fun `a drain measured from one sample is a dash`() {
        show(running(power = power().copy(batteryDrainPercentPerHour = Double.NaN)))

        assertEquals(NOT_MEASURED, compose.onNodeWithTag(TAG_DRAIN).fetchText().substringAfter(": "))
    }

    @Test
    fun `a phone with no barometer has a row saying it has none`() {
        show(running(sensors = listOf(sensor(SensorChannel.PRESSURE, present = false))))

        compose.onNodeWithText("Barometer: not on this phone").assertExists()
    }

    @Test
    fun `the achieved rate is shown against the rate the hardware claims`() {
        show(running(sensors = listOf(sensor(SensorChannel.ACCELEROMETER, achieved = 48f, claimed = 400f))))

        compose.onNodeWithText("Accelerometer: 48 Hz of 400 Hz").assertExists()
    }

    @Test
    fun `three tiers are all shown, including the ones never entered`() {
        show(running())

        SamplingTier.entries.forEach { compose.onNodeWithTag(tierTag(it.name)).assertExists() }
    }

    @Test
    fun `a rejection carries the suppression reason verbatim`() {
        show(running(rejections = listOf(rejection(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP))))

        compose.onNodeWithTag(rejectionTag(0)).assertExists()
        compose.onNodeWithText("CLASSIFIED_AS_DEVICE_DROP", substring = true).assertExists()
    }

    @Test
    fun `the engine's own explanation line is shown as it was written`() {
        show(running(rejections = listOf(rejection(SuppressionReason.NO_FREEFALL))))

        compose.onNodeWithText("DROP  conf=0.44 drop=0.81 | ff 0.08g/455ms").assertExists()
    }

    @Test
    fun `a reason this build does not know is not shown as another one`() {
        show(running(rejections = listOf(rejection(null))))

        compose.onNodeWithText("not recorded by this version", substring = true).assertExists()
    }

    @Test
    fun `an unreadable database is said, not shown as nothing to report`() {
        show(running(rejections = emptyList()).copy(rejectionsUnavailable = true))

        compose.onNodeWithTag(TAG_REJECTIONS_UNAVAILABLE).assertExists()
        compose.onNodeWithTag(TAG_REJECTIONS_NONE).assertDoesNotExist()
    }

    @Test
    fun `an engine that has rejected nothing says so, and is not the same line`() {
        show(running(rejections = emptyList()))

        compose.onNodeWithTag(TAG_REJECTIONS_NONE).assertExists()
        compose.onNodeWithTag(TAG_REJECTIONS_UNAVAILABLE).assertDoesNotExist()
    }

    @Test
    fun `every sensor channel is told apart from every other`() {
        var labels = emptyList<String>()
        compose.setContent {
            GuardianTheme { labels = SensorChannel.entries.map { stringResource(labelFor(it)) } }
        }
        compose.waitForIdle()

        assertEquals(SensorChannel.entries.size, labels.distinct().size)
    }

    @Test
    fun `every sampling tier is told apart from every other`() {
        var labels = emptyList<String>()
        compose.setContent {
            GuardianTheme { labels = SamplingTier.entries.map { stringResource(labelFor(it)) } }
        }
        compose.waitForIdle()

        assertEquals(SamplingTier.entries.size, labels.distinct().size)
    }

    @Test
    fun `the done button reports once`() {
        show(running())

        compose.onNodeWithTag(TAG_DONE).performScrollTo().performClick()

        assertEquals(1, done)
    }

    private fun SemanticsNodeInteraction.fetchText(): String =
        fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun sensor(
        channel: SensorChannel,
        present: Boolean = true,
        achieved: Float = 205f,
        claimed: Float = 400f,
    ) = SensorHealth(channel, present, achieved, claimed)

    private fun rejection(reason: SuppressionReason?) = RejectionSummary(
        rejectedAtEpochMillis = REJECTED_AT,
        reason = reason,
        explanation = "DROP  conf=0.44 drop=0.81 | ff 0.08g/455ms",
        fallConfidence = 0.44f,
        dropConfidence = 0.81f,
        hasTrace = false,
    )

    private fun refusal(hasVerdict: Boolean) = RefusedFallSummary(
        incidentId = "fall-2",
        liveIncidentId = "fall-1",
        reason = RefusalReason.COUNTDOWN_LIVE,
        hasVerdict = hasVerdict,
    )

    private fun power() = PowerSnapshot(
        tierNanos = SamplingTier.entries.associateWith { 0L },
        windowDays = 3,
        samplesProcessed = 1_000L,
        droppedSamples = 0L,
        batchDeliveries = 900L,
        schedulerFirings = 40L,
        minBatchSize = 8,
        maxBatchSize = 64,
        meanBatchSize = 12.4f,
        batteryDrainPercentPerHour = 1.4,
        batterySampleCount = 4,
    )

    private fun sensing() = SensingHealth(
        samplesDelivered = 1_002L,
        batchingEnabled = true,
        outOfOrderCount = 17L,
        clockResyncCount = 3L,
        clockOffsetNanos = 4_000_000L,
        lastEscalationLatencyNanos = 62_000_000L,
        p95EscalationLatencyNanos = 210_000_000L,
        escalationsObserved = 11L,
        escalationsNotObserved = 2L,
    )

    private fun running(
        sensors: List<SensorHealth> = listOf(sensor(SensorChannel.ACCELEROMETER)),
        power: PowerSnapshot = power(),
        rejections: List<RejectionSummary> = emptyList(),
        sensing: SensingHealth? = sensing(),
        diagnostic: String? = null,
        refusedFalls: List<RefusedFallSummary> = emptyList(),
        refusedFallsUnavailable: Boolean = false,
    ) = DiagnosticsSnapshot(
        running = true,
        engineState = EngineState.MONITORING,
        sensors = sensors,
        sensing = sensing,
        diagnostic = diagnostic,
        refusedFalls = refusedFalls,
        refusedFallsUnavailable = refusedFallsUnavailable,
        power = power,
        rejections = rejections,
    )

    private companion object {
        const val REJECTED_AT = 1_753_705_920_000L
    }

    @Test
    fun `a phone with nothing wrong says so, beside how many components were asked`() {
        show(DiagnosticsSnapshot(componentsReporting = 11))

        compose.onNodeWithTag(TAG_FAILURES_NONE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TAG_COMPONENTS_ASKED).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Components reporting: 11").assertIsDisplayed()
    }

    @Test
    fun `a component that failed is named, with its own words`() {
        show(
            DiagnosticsSnapshot(
                componentsReporting = 11,
                failures = listOf(
                    ComponentFailure("the alarm sound", "IllegalStateException: AudioTrack would not open"),
                ),
            ),
        )

        compose.onNodeWithTag(failureTag(0)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("the alarm sound").assertIsDisplayed()
        compose.onNodeWithText("IllegalStateException: AudioTrack would not open").assertIsDisplayed()
        compose.onNodeWithTag(TAG_FAILURES_NONE).assertDoesNotExist()
    }

    @Test
    fun `a screen asked nothing reports zero rather than implying health`() {
        show(DiagnosticsSnapshot())

        compose.onNodeWithText("Components reporting: 0").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `several failures are each drawn`() {
        show(
            DiagnosticsSnapshot(
                componentsReporting = 11,
                failures = listOf(
                    ComponentFailure("finding your location", "permission refused"),
                    ComponentFailure("the vibration", "this device has no vibrator"),
                ),
            ),
        )

        compose.onNodeWithTag(failureTag(0)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(failureTag(1)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a clamped sensitivity says what is running and what was chosen`() {
        show(
            DiagnosticsSnapshot(
                running = true,
                sensitivity = SensitivityStatus(
                    chosen = SensitivityProfile.FRAIL,
                    effective = SensitivityProfile.BALANCED,
                ),
            ),
        )

        compose.onNodeWithTag(TAG_SENSITIVITY).performScrollTo().assertTextEquals("Sensitivity: BALANCED")
        compose.onNodeWithTag(TAG_SENSITIVITY_CLAMPED).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(
            "Set to FRAIL, but this phone has no gyroscope, so Guardian is watching less sensitively than that.",
        ).assertIsDisplayed()
    }

    @Test
    fun `an unclamped sensitivity is stated without an explanation`() {
        show(
            DiagnosticsSnapshot(
                running = true,
                sensitivity = SensitivityStatus(
                    chosen = SensitivityProfile.FRAIL,
                    effective = SensitivityProfile.FRAIL,
                ),
            ),
        )

        compose.onNodeWithTag(TAG_SENSITIVITY).performScrollTo().assertTextEquals("Sensitivity: FRAIL")
        compose.onNodeWithTag(TAG_SENSITIVITY_CLAMPED).assertDoesNotExist()
    }

    @Test
    fun `a stopped Guardian names no sensitivity`() {
        show(DiagnosticsSnapshot(running = false))

        compose.onNodeWithTag(TAG_SENSITIVITY).assertDoesNotExist()
        compose.onNodeWithTag(TAG_SENSITIVITY_CLAMPED).assertDoesNotExist()
    }
}
