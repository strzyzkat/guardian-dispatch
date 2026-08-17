package com.checkyoursenior.guardian.common

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VirtualTimeTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)

    @Test
    fun the_clock_starts_where_it_is_told_and_does_not_drift() {
        val c = VirtualClock(startNanos = 12_345)
        assertEquals(12_345L, c.nowNanos())
        assertEquals(12_345L, c.nowNanos(), "reading the clock must not advance it")
    }

    @Test
    fun a_task_fires_when_its_deadline_is_reached_and_not_before() {
        var fired = false
        scheduler.scheduleAfter(1_000, "test") { fired = true }

        clock.advanceBy(999)
        assertTrue(!fired, "fired early")

        clock.advanceBy(1)
        assertTrue(fired)
    }

    @Test
    fun a_task_observes_the_time_it_was_scheduled_for() {
        var observed = -1L
        scheduler.scheduleAfter(1_000, "test") { observed = clock.nowNanos() }

        clock.advanceBy(5_000)
        assertEquals(1_000L, observed)
        assertEquals(5_000L, clock.nowNanos())
    }

    @Test
    fun tasks_fire_in_deadline_order_regardless_of_scheduling_order() {
        val order = mutableListOf<String>()
        scheduler.scheduleAfter(300, "third") { order += "third" }
        scheduler.scheduleAfter(100, "first") { order += "first" }
        scheduler.scheduleAfter(200, "second") { order += "second" }

        clock.advanceBy(1_000)
        assertEquals(listOf("first", "second", "third"), order)
    }

    @Test
    fun tasks_with_the_same_deadline_fire_in_scheduling_order() {
        val order = mutableListOf<String>()
        scheduler.scheduleAfter(100, "a") { order += "a" }
        scheduler.scheduleAfter(100, "b") { order += "b" }

        clock.advanceBy(100)
        assertEquals(listOf("a", "b"), order)
    }

    @Test
    fun a_zero_delay_task_does_not_run_re_entrantly() {
        val order = mutableListOf<String>()
        scheduler.scheduleAfter(0, "outer") {
            order += "outer-start"
            scheduler.scheduleAfter(0, "inner") { order += "inner" }
            order += "outer-end"
        }

        clock.runDueTasks()
        assertEquals(listOf("outer-start", "outer-end", "inner"), order)
    }

    @Test
    fun cancelling_before_the_deadline_prevents_the_task() {
        var fired = false
        val handle = scheduler.scheduleAfter(1_000, "test") { fired = true }
        handle.cancel()

        clock.advanceBy(5_000)
        assertTrue(!fired)
        assertEquals(0, scheduler.pendingCount)
    }

    @Test
    fun cancelling_an_already_run_task_is_a_no_op() {
        var count = 0
        val handle = scheduler.scheduleAfter(100, "test") { count++ }
        clock.advanceBy(100)
        assertEquals(1, count)

        handle.cancel()
        clock.advanceBy(1_000)
        assertEquals(1, count)
    }

    @Test
    fun a_periodic_task_repeats_on_its_period() {
        var count = 0
        scheduler.schedulePeriodic(200, "tick") { count++ }

        clock.advanceBy(1_000)
        assertEquals(5, count)
    }

    @Test
    fun a_periodic_task_can_cancel_itself_from_inside_its_own_body() {
        var count = 0
        lateinit var handle: com.checkyoursenior.contract.Cancellable
        handle = scheduler.schedulePeriodic(100, "tick") {
            count++
            if (count == 3) handle.cancel()
        }

        clock.advanceBy(10_000)
        assertEquals(3, count)
    }

    @Test
    fun fifteen_seconds_of_two_hundred_hertz_ticking_costs_no_wall_clock() {
        var ticks = 0
        scheduler.schedulePeriodic(5_000_000, "immobility") { ticks++ }

        clock.advanceBySeconds(15.0)
        assertEquals(3_000, ticks)
    }

    @Test
    fun time_never_runs_backwards() {
        clock.advanceBy(1_000)
        assertFailsWith<IllegalArgumentException> { clock.advanceBy(-1) }
        assertFailsWith<IllegalArgumentException> { clock.advanceTo(500) }
    }

    @Test
    fun a_negative_delay_is_rejected_rather_than_fired_immediately() {
        assertFailsWith<IllegalArgumentException> { scheduler.scheduleAfter(-1, "test") {} }
        assertFailsWith<IllegalArgumentException> { scheduler.schedulePeriodic(0, "test") {} }
    }

    @Test
    fun a_clock_with_no_scheduler_still_advances() {
        val lone = VirtualClock(startNanos = 10)
        lone.advanceBy(90)
        assertEquals(100L, lone.nowNanos())
    }

    @Test
    fun tags_record_what_was_scheduled_and_what_ran() {
        scheduler.scheduleAfter(100, "armed-hold") {}
        scheduler.scheduleAfter(999_999, "cooldown") {}

        clock.advanceBy(100)

        assertEquals(listOf("armed-hold", "cooldown"), scheduler.scheduledTags)
        assertEquals(listOf("armed-hold"), scheduler.firedTags)
    }
}
