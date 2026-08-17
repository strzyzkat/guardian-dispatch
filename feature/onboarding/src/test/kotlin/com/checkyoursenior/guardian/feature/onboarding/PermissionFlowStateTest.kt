package com.checkyoursenior.guardian.feature.onboarding

import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionFlowStateTest {
    @Test
    fun `a first run asks everything, in the doc's order`() {
        val flow = PermissionFlowState(fakePermissionInspector())

        assertEquals(PermissionStep.NOTIFICATIONS, flow.current)
        assertEquals(1, flow.stepNumber)
        assertEquals(PermissionStep.entries.size, flow.stepCount)
    }

    @Test
    fun `a second run skips what the platform has already granted`() {
        val flow = PermissionFlowState(
            fakePermissionInspector(
                mapOf(
                    PermissionStep.NOTIFICATIONS to PermissionOutcome.GRANTED,
                    PermissionStep.ACTIVITY_RECOGNITION to PermissionOutcome.GRANTED,
                    PermissionStep.FINE_LOCATION to PermissionOutcome.GRANTED,
                ),
            ),
        )

        assertEquals(PermissionStep.BACKGROUND_LOCATION, flow.current)
        assertEquals(emptyList<SetupGap>(), flow.gaps)
    }

    @Test
    fun `an ask the platform cannot answer is left for the person, not recorded as a refusal`() {
        val flow = PermissionFlowState(fakePermissionInspector())

        assertEquals(emptyMap<PermissionStep, PermissionOutcome>(), flow.progress.outcomes)
        assertEquals(emptyList<SetupGap>(), flow.gaps)
    }

    @Test
    fun `the progress counter counts the screens this phone will actually show`() {
        val old = PermissionFlowState(
            fakePermissionInspector(
                mapOf(
                    PermissionStep.NOTIFICATIONS to PermissionOutcome.UNNECESSARY,
                    PermissionStep.ACTIVITY_RECOGNITION to PermissionOutcome.UNNECESSARY,
                    PermissionStep.BACKGROUND_LOCATION to PermissionOutcome.UNNECESSARY,
                ),
            ),
        )

        assertEquals(4, old.stepCount)
        assertEquals(PermissionStep.FINE_LOCATION, old.current)
        assertEquals(1, old.stepNumber)
    }

    @Test
    fun `answering advances one screen at a time`() {
        val flow = PermissionFlowState(fakePermissionInspector())

        flow.record(PermissionOutcome.GRANTED)
        assertEquals(PermissionStep.ACTIVITY_RECOGNITION, flow.current)
        assertEquals(2, flow.stepNumber)

        flow.skip()
        assertEquals(PermissionStep.FINE_LOCATION, flow.current)
        assertEquals(listOf(SetupGap.NO_GAIT_CONTEXT), flow.gaps)
    }

    @Test
    fun `a whole flow of refusals ends complete, with one consequence each`() {
        val flow = PermissionFlowState(fakePermissionInspector())

        flow.record(PermissionOutcome.GRANTED)
        while (!flow.isComplete) flow.skip()

        assertTrue(flow.isComplete)
        assertNull(flow.current)
        assertEquals(
            listOf(
                SetupGap.NO_GAIT_CONTEXT,
                SetupGap.NO_LOCATION_IN_ALERT,
                SetupGap.NO_VITALS_IN_ALERT,
                SetupGap.MAY_BE_KILLED,
                SetupGap.SMS_NEEDS_A_TAP,
            ),
            flow.gaps,
        )
    }

    @Test
    fun `recording against a finished flow is a failure rather than a guess`() {
        val flow = PermissionFlowState(fakePermissionInspector())
        flow.record(PermissionOutcome.GRANTED)
        while (!flow.isComplete) flow.skip()

        assertThrows(IllegalStateException::class.java) { flow.record(PermissionOutcome.GRANTED) }
        assertThrows(IllegalStateException::class.java) { flow.skip() }
    }

    @Test
    fun `coming back from a settings screen folds in what changed`() {
        val answers = mutableMapOf<PermissionStep, PermissionOutcome>()
        val flow = PermissionFlowState(fakePermissionInspector(answers))
        flow.record(PermissionOutcome.GRANTED)
        flow.record(PermissionOutcome.GRANTED)
        flow.record(PermissionOutcome.GRANTED)
        flow.record(PermissionOutcome.GRANTED)
        assertEquals(PermissionStep.HEALTH_CONNECT, flow.current)

        answers[PermissionStep.HEALTH_CONNECT] = PermissionOutcome.GRANTED
        flow.refresh()

        assertEquals(PermissionStep.BATTERY_OPTIMISATION, flow.current)
    }

    @Test
    fun `coming back without granting stays on the same screen`() {
        val flow = PermissionFlowState(fakePermissionInspector())
        repeat(times = 4) { flow.record(PermissionOutcome.GRANTED) }
        assertEquals(PermissionStep.HEALTH_CONNECT, flow.current)

        flow.refresh()

        assertEquals(PermissionStep.HEALTH_CONNECT, flow.current)
        assertEquals(emptyList<SetupGap>(), flow.gaps)
    }

    @Test
    fun `refreshing a finished flow does nothing`() {
        val flow = PermissionFlowState(fakePermissionInspector())
        flow.record(PermissionOutcome.GRANTED)
        while (!flow.isComplete) flow.skip()
        val before = flow.progress

        flow.refresh()

        assertEquals(before, flow.progress)
    }
}
