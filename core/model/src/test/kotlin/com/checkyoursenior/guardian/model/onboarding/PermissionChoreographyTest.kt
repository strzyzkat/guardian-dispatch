package com.checkyoursenior.guardian.model.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PermissionChoreographyTest {
    @Test
    fun `asks in the order the doc gives, one at a time`() {
        val expected = listOf(
            PermissionStep.NOTIFICATIONS,
            PermissionStep.ACTIVITY_RECOGNITION,
            PermissionStep.FINE_LOCATION,
            PermissionStep.BACKGROUND_LOCATION,
            PermissionStep.HEALTH_CONNECT,
            PermissionStep.BATTERY_OPTIMISATION,
            PermissionStep.SEND_SMS,
        )

        val walked = buildList {
            var progress = PermissionProgress()
            while (true) {
                val step = progress.next() ?: break
                add(step)
                progress = progress.record(step, PermissionOutcome.GRANTED)
            }
        }

        assertEquals(expected, walked)
        assertEquals(expected.size, PermissionStep.entries.size, "a step was added without a screen order")
    }

    @Test
    fun `never offers two asks at once`() {
        val fresh = PermissionProgress()

        assertEquals(PermissionStep.NOTIFICATIONS, fresh.next())
        assertEquals(
            PermissionStep.ACTIVITY_RECOGNITION,
            fresh.record(PermissionStep.NOTIFICATIONS, PermissionOutcome.GRANTED).next(),
        )
    }

    @Test
    fun `asks background location only after foreground is granted`() {
        val granted = PermissionProgress()
            .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.GRANTED)
            .record(PermissionStep.ACTIVITY_RECOGNITION, PermissionOutcome.GRANTED)
            .record(PermissionStep.FINE_LOCATION, PermissionOutcome.GRANTED)

        assertEquals(PermissionStep.BACKGROUND_LOCATION, granted.next())
    }

    @Test
    fun `skips the background screen entirely when foreground was refused`() {
        listOf(PermissionOutcome.DENIED, PermissionOutcome.SKIPPED).forEach { refusal ->
            val refused = PermissionProgress()
                .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.GRANTED)
                .record(PermissionStep.ACTIVITY_RECOGNITION, PermissionOutcome.GRANTED)
                .record(PermissionStep.FINE_LOCATION, refusal)

            assertEquals(PermissionStep.HEALTH_CONNECT, refused.next(), "$refusal")
        }
    }

    @Test
    fun `a step whose prerequisite the platform does not gate is still asked`() {
        val progress = PermissionProgress()
            .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.UNNECESSARY)
            .record(PermissionStep.ACTIVITY_RECOGNITION, PermissionOutcome.GRANTED)
            .record(PermissionStep.FINE_LOCATION, PermissionOutcome.UNNECESSARY)

        assertEquals(PermissionStep.BACKGROUND_LOCATION, progress.next())
    }

    @Test
    fun `offers Skip for now on everything except notifications`() {
        val notSkippable = PermissionStep.entries.filterNot { it.skippable }

        assertEquals(listOf(PermissionStep.NOTIFICATIONS), notSkippable)
    }

    @Test
    fun `skipping the one step that has no skip is a failure rather than a quiet no-op`() {
        val thrown = assertFailsWith<IllegalArgumentException> {
            PermissionProgress().skip(PermissionStep.NOTIFICATIONS)
        }

        assertTrue(thrown.message.orEmpty().contains("NOTIFICATIONS"), thrown.message)
    }

    @Test
    fun `skipping records a skip rather than a denial`() {
        val progress = PermissionProgress().skip(PermissionStep.SEND_SMS)

        assertEquals(PermissionOutcome.SKIPPED, progress.outcomes[PermissionStep.SEND_SMS])
    }

    @Test
    fun `a flow where everything was granted leaves nothing to tell Home about`() {
        var progress = PermissionProgress()
        while (true) {
            val step = progress.next() ?: break
            progress = progress.record(step, PermissionOutcome.GRANTED)
        }

        assertTrue(progress.isComplete)
        assertEquals(emptyList(), progress.gaps())
    }

    @Test
    fun `surfaces one consequence per refused ask, in the order they were met`() {
        val progress = PermissionProgress()
            .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.GRANTED)
            .skip(PermissionStep.ACTIVITY_RECOGNITION)
            .record(PermissionStep.FINE_LOCATION, PermissionOutcome.GRANTED)
            .skip(PermissionStep.BACKGROUND_LOCATION)
            .record(PermissionStep.HEALTH_CONNECT, PermissionOutcome.DENIED)
            .record(PermissionStep.BATTERY_OPTIMISATION, PermissionOutcome.GRANTED)
            .skip(PermissionStep.SEND_SMS)

        assertEquals(
            listOf(
                SetupGap.NO_GAIT_CONTEXT,
                SetupGap.NO_LOCATION_WHEN_CLOSED,
                SetupGap.NO_VITALS_IN_ALERT,
                SetupGap.SMS_NEEDS_A_TAP,
            ),
            progress.gaps(),
        )
    }

    @Test
    fun `a location refusal is one consequence and not two`() {
        val progress = PermissionProgress()
            .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.GRANTED)
            .record(PermissionStep.ACTIVITY_RECOGNITION, PermissionOutcome.GRANTED)
            .skip(PermissionStep.FINE_LOCATION)
            .record(PermissionStep.HEALTH_CONNECT, PermissionOutcome.GRANTED)
            .record(PermissionStep.BATTERY_OPTIMISATION, PermissionOutcome.GRANTED)
            .record(PermissionStep.SEND_SMS, PermissionOutcome.GRANTED)

        assertTrue(progress.isComplete)
        assertEquals(listOf(SetupGap.NO_LOCATION_IN_ALERT), progress.gaps())
    }

    @Test
    fun `a platform that does not gate an ask is not a gap`() {
        val progress = PermissionProgress()
            .record(PermissionStep.NOTIFICATIONS, PermissionOutcome.UNNECESSARY)

        assertEquals(emptyList(), progress.gaps())
    }

    @Test
    fun `every skippable step has a consequence and the unskippable one has none`() {
        PermissionStep.entries.forEach { step ->
            if (step.skippable) {
                assertTrue(step.costOfSkipping != null, "$step is skippable with nothing to tell Home")
            } else {
                assertNull(step.costOfSkipping, "$step cannot be skipped, so it cannot cost anything")
            }
        }
    }

    @Test
    fun `every consequence belongs to exactly one step, bar the ones with no permission behind them`() {
        val costs = PermissionStep.entries.mapNotNull { it.costOfSkipping }
        val notFromAPermission = setOf(SetupGap.NO_CONTACTS)

        assertEquals(costs.size, costs.toSet().size, "two steps report the same gap")
        assertEquals(
            SetupGap.entries.toSet() - notFromAPermission,
            costs.toSet(),
            "a SetupGap nothing produces, and not one of the ones exempted by name",
        )
        assertTrue(
            notFromAPermission.none { it in costs },
            "a gap exempted here is in fact produced by a step; remove it from the exemption",
        )
    }

    @Test
    fun `a fresh flow has asked nothing and is not complete`() {
        val fresh = PermissionProgress()

        assertFalse(fresh.isComplete)
        assertEquals(emptyList(), fresh.gaps())
        assertEquals(emptyMap(), fresh.outcomes)
    }
}
