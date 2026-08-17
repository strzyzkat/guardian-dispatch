package com.checkyoursenior.guardian.feature.onboarding

import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingStateTest {
    private var contacts = 0

    private fun state(
        permissions: PermissionFlowState = PermissionFlowState(everythingAnswered()),
    ) = OnboardingState(permissions) { contacts }

    private fun everythingAnswered() =
        fakePermissionInspector(PermissionStep.entries.associateWith { PermissionOutcome.GRANTED })

    @Test
    fun `the stages are the ones the flow names, in its order`() {
        assertEquals(
            listOf(
                OnboardingStage.WELCOME,
                OnboardingStage.HOW_IT_WORKS,
                OnboardingStage.PERMISSIONS,
                OnboardingStage.CONTACTS,
                OnboardingStage.SENSITIVITY,
                OnboardingStage.SELF_TEST,
            ),
            OnboardingStage.entries,
        )
    }

    @Test
    fun `a flow with everything in hand walks from welcome to the self-test`() {
        contacts = 1
        val flow = state()

        val walked = buildList {
            add(flow.stage)
            while (flow.advance() && !flow.isFinished) add(flow.stage)
        }

        assertEquals(OnboardingStage.entries, walked)
        assertTrue(flow.isFinished)
    }

    @Test
    fun `refuses to leave the contacts screen with nobody to alert`() {
        contacts = 0
        val flow = state()
        repeat(times = 3) { flow.advance() }
        assertEquals(OnboardingStage.CONTACTS, flow.stage)

        assertFalse(flow.canAdvance)
        assertFalse(flow.advance())
        assertEquals(OnboardingStage.CONTACTS, flow.stage)

        contacts = 1

        assertTrue(flow.canAdvance)
        assertTrue(flow.advance())
        assertEquals(OnboardingStage.SENSITIVITY, flow.stage)
    }

    @Test
    fun `the permission stage will not be left with an ask still pending`() {
        contacts = 1
        val pending = PermissionFlowState(fakePermissionInspector())
        val flow = state(pending)
        repeat(times = 2) { flow.advance() }
        assertEquals(OnboardingStage.PERMISSIONS, flow.stage)

        assertFalse(flow.canAdvance)
        assertFalse(flow.advance())

        pending.record(PermissionOutcome.GRANTED)
        while (!pending.isComplete) pending.skip()

        assertTrue(flow.advance())
        assertEquals(OnboardingStage.CONTACTS, flow.stage)
    }

    @Test
    fun `welcome and sensitivity are passed without conditions`() {
        contacts = 0
        val flow = state()

        assertTrue(flow.canAdvance)
        assertTrue(flow.advance())
        assertTrue(flow.canAdvance)
    }

    @Test
    fun `back walks the flow in reverse and stops at the first screen`() {
        contacts = 1
        val flow = state()
        repeat(times = 2) { flow.advance() }
        assertEquals(OnboardingStage.PERMISSIONS, flow.stage)

        assertTrue(flow.back())
        assertEquals(OnboardingStage.HOW_IT_WORKS, flow.stage)
        assertTrue(flow.back())
        assertEquals(OnboardingStage.WELCOME, flow.stage)

        assertFalse(flow.back())
        assertEquals(OnboardingStage.WELCOME, flow.stage)
    }

    @Test
    fun `a gate blocks going forward and never going back`() {
        contacts = 0
        val flow = state()
        repeat(times = 3) { flow.advance() }
        assertEquals(OnboardingStage.CONTACTS, flow.stage)
        assertFalse(flow.canAdvance)

        assertTrue(flow.back())
        assertEquals(OnboardingStage.PERMISSIONS, flow.stage)
    }

    @Test
    fun `finishing the self-test finishes onboarding, and going back un-finishes it`() {
        contacts = 1
        val flow = state()
        while (flow.stage != OnboardingStage.SELF_TEST) flow.advance()
        assertFalse(flow.isFinished)

        assertTrue(flow.advance())
        assertTrue(flow.isFinished)

        assertTrue(flow.back())
        assertEquals(OnboardingStage.SENSITIVITY, flow.stage)

        assertTrue(flow.advance())
        assertEquals(OnboardingStage.SELF_TEST, flow.stage)
        assertFalse("the self-test has to be run again to finish again", flow.isFinished)
    }
}
