package com.checkyoursenior.guardian.common

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RingBuffer3fTest {
    @Test
    fun holds_samples_in_arrival_order() {
        val buf = RingBuffer3f(capacity = 4)
        buf.add(10, 1f, 2f, 3f)
        buf.add(20, 4f, 5f, 6f)

        assertEquals(2, buf.size)
        assertEquals(10L, buf.timestampAt(0))
        assertEquals(1f, buf.v0At(0))
        assertEquals(6f, buf.v2At(1))
    }

    @Test
    fun wraps_and_drops_the_oldest() {
        val buf = RingBuffer3f(capacity = 3)
        repeat(5) { i -> buf.add(i * 10L, i.toFloat(), 0f, 0f) }

        assertEquals(3, buf.size)
        assertEquals(20L, buf.timestampAt(0), "oldest surviving sample")
        assertEquals(40L, buf.timestampAt(2), "newest sample")
        assertEquals(2f, buf.v0At(0))
    }

    @Test
    fun a_capacity_of_one_still_works() {
        val buf = RingBuffer3f(capacity = 1)
        buf.add(1, 9f, 0f, 0f)
        buf.add(2, 8f, 0f, 0f)
        assertEquals(1, buf.size)
        assertEquals(2L, buf.timestampAt(0))
        assertEquals(8f, buf.v0At(0))
    }

    @Test
    fun rejects_a_nonsensical_capacity() {
        assertFailsWith<IllegalArgumentException> { RingBuffer3f(0) }
        assertFailsWith<IllegalArgumentException> { RingBuffer3f(-1) }
    }

    @Test
    fun index_out_of_range_is_a_programming_error_not_silent_garbage() {
        val buf = RingBuffer3f(capacity = 4)
        buf.add(1, 0f, 0f, 0f)
        assertFailsWith<IndexOutOfBoundsException> { buf.timestampAt(1) }
        assertFailsWith<IndexOutOfBoundsException> { buf.timestampAt(-1) }
    }

    @Test
    fun window_iteration_is_inclusive_at_both_ends() {
        val buf = RingBuffer3f(capacity = 16)
        repeat(10) { i -> buf.add(i * 10L, i.toFloat(), 0f, 0f) }

        val seen = mutableListOf<Long>()
        buf.forEachInWindow(from = 30, to = 60) { t, _, _, _ -> seen += t }

        assertEquals(listOf(30L, 40L, 50L, 60L), seen)
    }

    @Test
    fun window_iteration_yields_oldest_first() {
        val buf = RingBuffer3f(capacity = 8)
        repeat(8) { i -> buf.add(i * 10L, i.toFloat(), 0f, 0f) }

        var previous = Long.MIN_VALUE
        buf.forEachInWindow(0, 100) { t, _, _, _ ->
            assertTrue(t > previous, "window iteration went backwards at $t")
            previous = t
        }
    }

    @Test
    fun an_empty_window_visits_nothing() {
        val buf = RingBuffer3f(capacity = 8)
        repeat(4) { i -> buf.add(i * 10L, 1f, 0f, 0f) }

        var visits = 0
        buf.forEachInWindow(1_000, 2_000) { _, _, _, _ -> visits++ }
        assertEquals(0, visits)
    }

    @Test
    fun a_window_wider_than_the_buffer_visits_everything_it_has() {
        val buf = RingBuffer3f(capacity = 4)
        repeat(9) { i -> buf.add(i * 10L, 1f, 0f, 0f) }

        var visits = 0
        buf.forEachInWindow(Long.MIN_VALUE / 2, Long.MAX_VALUE / 2) { _, _, _, _ -> visits++ }
        assertEquals(4, visits)
    }

    @Test
    fun countInWindow_agrees_with_iteration() {
        val buf = RingBuffer3f(capacity = 32)
        repeat(20) { i -> buf.add(i * 5L, 0f, 0f, 0f) }

        var visits = 0
        buf.forEachInWindow(25, 75) { _, _, _, _ -> visits++ }
        assertEquals(visits, buf.countInWindow(25, 75))
    }

    @Test
    fun out_of_order_timestamps_are_counted_not_crashed_on() {
        val buf = RingBuffer3f(capacity = 8)
        buf.add(100, 1f, 0f, 0f)
        buf.add(90, 2f, 0f, 0f)
        buf.add(110, 3f, 0f, 0f)

        assertEquals(3, buf.size)
        assertEquals(1, buf.outOfOrderCount)

        var visits = 0
        buf.forEachInWindow(0, 1_000) { _, _, _, _ -> visits++ }
        assertEquals(3, visits)
    }

    @Test
    fun duplicate_timestamps_are_kept() {
        val buf = RingBuffer3f(capacity = 8)
        buf.add(100, 1f, 0f, 0f)
        buf.add(100, 2f, 0f, 0f)

        assertEquals(2, buf.size)
        assertEquals(2, buf.countInWindow(100, 100))
        assertEquals(0, buf.outOfOrderCount, "equal timestamps are not out of order")
    }

    @Test
    fun NaN_values_are_stored_verbatim_for_the_caller_to_reject() {
        val buf = RingBuffer3f(capacity = 4)
        buf.add(1, Float.NaN, 0f, 0f)
        assertTrue(buf.v0At(0).isNaN())
    }

    @Test
    fun clear_resets_size_and_the_disorder_counter() {
        val buf = RingBuffer3f(capacity = 4)
        buf.add(10, 1f, 0f, 0f)
        buf.add(5, 1f, 0f, 0f)
        buf.clear()

        assertEquals(0, buf.size)
        assertEquals(0, buf.outOfOrderCount)
        assertEquals(0L, buf.samplesAdded)
        assertEquals(0f, buf.outOfOrderRatio)
        assertEquals(Long.MIN_VALUE, buf.newestTimestampNanos)
    }

    @Test
    fun the_disorder_ratio_is_measured_against_everything_added_not_against_what_survived() {
        val buf = RingBuffer3f(capacity = 4)
        buf.add(100, 0f, 0f, 0f)
        buf.add(90, 0f, 0f, 0f)
        repeat(18) { i -> buf.add(200L + i, 0f, 0f, 0f) }

        assertEquals(4, buf.size, "the buffer has wrapped five times over")
        assertEquals(20L, buf.samplesAdded)
        assertEquals(1, buf.outOfOrderCount)
        assertEquals(1f / 20f, buf.outOfOrderRatio)
    }

    @Test
    fun an_empty_buffer_has_no_disorder_rather_than_a_division_by_zero() {
        assertEquals(0f, RingBuffer3f(capacity = 4).outOfOrderRatio)
    }

    @Test
    fun newest_and_oldest_timestamps_track_the_contents() {
        val buf = RingBuffer3f(capacity = 3)
        assertEquals(Long.MIN_VALUE, buf.newestTimestampNanos)

        repeat(5) { i -> buf.add(i * 10L, 0f, 0f, 0f) }
        assertEquals(40L, buf.newestTimestampNanos)
        assertEquals(20L, buf.oldestTimestampNanos)
    }

    @Test
    fun add_allocates_nothing_in_steady_state() {
        assumeTrue(AllocationProbe.isSupported, "this JVM cannot measure thread allocation")

        val buf = RingBuffer3f(capacity = 1_024)
        repeat(2_000) { i -> buf.add(i.toLong(), 1f, 2f, 3f) }

        val before = AllocationProbe.threadAllocatedBytes()
        repeat(100_000) { i -> buf.add(i.toLong(), 1f, 2f, 3f) }
        val allocated = AllocationProbe.threadAllocatedBytes() - before

        assertTrue(
            allocated < 64 * 1024,
            "RingBuffer3f.add allocated $allocated bytes over 100k samples",
        )
    }
}
