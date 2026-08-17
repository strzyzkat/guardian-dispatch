package com.checkyoursenior.guardian.common

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ScalarRingBufferTest {
    @Test
    fun wraps_like_its_three_axis_sibling() {
        val buf = ScalarRingBuffer(capacity = 3)
        repeat(5) { i -> buf.add(i * 10L, 1000f + i) }

        assertEquals(3, buf.size)
        assertEquals(20L, buf.oldestTimestampNanos)
        assertEquals(40L, buf.newestTimestampNanos)
        assertEquals(1004f, buf.newestValue)
    }

    @Test
    fun rejects_a_nonsensical_capacity() {
        assertFailsWith<IllegalArgumentException> { ScalarRingBuffer(0) }
    }

    @Test
    fun counts_regressing_timestamps_as_a_ratio_over_everything_added() {
        val buf = ScalarRingBuffer(capacity = 4)
        buf.add(100, 1013f)
        buf.add(90, 1013f)
        repeat(18) { i -> buf.add(200L + i, 1013f) }

        assertEquals(20L, buf.samplesAdded)
        assertEquals(1, buf.outOfOrderCount)
        assertEquals(1f / 20f, buf.outOfOrderRatio)
    }

    @Test
    fun clear_resets_the_disorder_counters() {
        val buf = ScalarRingBuffer(capacity = 4)
        buf.add(10, 1013f)
        buf.add(5, 1013f)
        buf.clear()

        assertEquals(0, buf.outOfOrderCount)
        assertEquals(0L, buf.samplesAdded)
        assertEquals(0f, buf.outOfOrderRatio, "an empty buffer has no disorder, not a NaN")
    }

    @Test
    fun newest_value_of_an_empty_buffer_is_unmeasurable() {
        assertTrue(ScalarRingBuffer(4).newestValue.isNaN())
    }

    @Test
    fun median_of_an_odd_window_is_the_middle_value() {
        val buf = ScalarRingBuffer(capacity = 8)
        listOf(1013.1f, 1013.5f, 1013.2f).forEachIndexed { i, p -> buf.add(i * 1_000L, p) }

        assertEquals(1013.2f, buf.medianInWindow(0, 10_000), 1e-4f)
    }

    @Test
    fun median_of_an_even_window_averages_the_middle_pair() {
        val buf = ScalarRingBuffer(capacity = 8)
        listOf(1f, 2f, 3f, 4f).forEachIndexed { i, p -> buf.add(i * 1_000L, p) }

        assertEquals(2.5f, buf.medianInWindow(0, 10_000), 1e-6f)
    }

    @Test
    fun median_ignores_a_spike_that_would_wreck_a_mean() {
        val buf = ScalarRingBuffer(capacity = 16)
        val readings = listOf(1013.10f, 1013.12f, 1013.60f, 1013.11f, 1013.09f)
        readings.forEachIndexed { i, p -> buf.add(i * 1_000_000_000L, p) }

        val median = buf.medianInWindow(0, 10_000_000_000L)
        assertEquals(1013.11f, median, 1e-4f)

        val mean = readings.sum() / readings.size
        assertTrue(mean > median, "the spike should drag the mean but not the median")
    }

    @Test
    fun median_of_an_empty_window_is_unmeasurable_not_zero() {
        val buf = ScalarRingBuffer(capacity = 8)
        buf.add(0, 1013f)
        assertTrue(buf.medianInWindow(5_000, 9_000).isNaN())
    }

    @Test
    fun median_skips_NaN_readings() {
        val buf = ScalarRingBuffer(capacity = 8)
        buf.add(0, 1013f)
        buf.add(1, Float.NaN)
        buf.add(2, 1015f)

        assertEquals(1014f, buf.medianInWindow(0, 10), 1e-6f)
    }

    @Test
    fun median_over_a_wrapped_buffer_sees_only_live_samples() {
        val buf = ScalarRingBuffer(capacity = 3)
        listOf(100f, 200f, 300f, 400f, 500f).forEachIndexed { i, p -> buf.add(i.toLong(), p) }

        assertEquals(400f, buf.medianInWindow(0, 10), 1e-6f)
    }

    @Test
    fun median_allocates_nothing() {
        assumeTrue(AllocationProbe.isSupported, "this JVM cannot measure thread allocation")

        val buf = ScalarRingBuffer(capacity = 256)
        repeat(256) { i -> buf.add(i.toLong(), 1013f + (i % 7)) }
        repeat(100) { buf.medianInWindow(0, 300) }

        val before = AllocationProbe.threadAllocatedBytes()
        repeat(10_000) { buf.medianInWindow(0, 300) }
        val allocated = AllocationProbe.threadAllocatedBytes() - before

        assertTrue(allocated < 64 * 1024, "medianInWindow allocated $allocated bytes over 10k calls")
    }
}
