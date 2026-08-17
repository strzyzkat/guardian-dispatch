package com.checkyoursenior.guardian.model.power

import com.checkyoursenior.contract.SamplingTier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TierHistogramTest {
    private val hour = 3_600_000_000_000L

    @Test
    fun nanoseconds_accumulate_per_tier() {
        val histogram = TierHistogram()

        histogram.record(DAY, SamplingTier.VIGILANT, hour)
        histogram.record(DAY, SamplingTier.VIGILANT, hour)
        histogram.record(DAY, SamplingTier.ARMED, 3_000_000_000L)

        assertEquals(2 * hour, histogram.nanosIn(SamplingTier.VIGILANT))
        assertEquals(3_000_000_000L, histogram.nanosIn(SamplingTier.ARMED))
        assertEquals(0L, histogram.nanosIn(SamplingTier.DORMANT))
        assertEquals(2 * hour + 3_000_000_000L, histogram.totalNanos)
    }

    @Test
    fun the_window_is_seven_days_and_the_eighth_evicts_the_first() {
        val histogram = TierHistogram()

        for (day in DAY until DAY + 8) histogram.record(day, SamplingTier.VIGILANT, hour)

        assertEquals(7, histogram.days.size, "the window is seven days")
        assertEquals(7 * hour, histogram.nanosIn(SamplingTier.VIGILANT), "day one is still counted")
        assertEquals(DAY + 1, histogram.days.first(), "the oldest day survived eviction")
        assertEquals(DAY + 7, histogram.days.last())
    }

    @Test
    fun a_gap_in_the_days_does_not_widen_the_window() {
        val histogram = TierHistogram()
        histogram.record(DAY, SamplingTier.VIGILANT, hour)

        histogram.record(DAY + 14, SamplingTier.VIGILANT, hour)

        assertEquals(listOf(DAY + 14), histogram.days)
        assertEquals(hour, histogram.nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun a_day_older_than_the_window_is_refused_rather_than_reviving_it() {
        val histogram = TierHistogram()
        histogram.record(DAY + 10, SamplingTier.VIGILANT, hour)

        histogram.record(DAY, SamplingTier.ARMED, hour)

        assertEquals(listOf(DAY + 10), histogram.days)
        assertEquals(0L, histogram.nanosIn(SamplingTier.ARMED), "a stale day must not be admitted")
    }

    @Test
    fun a_negative_duration_is_refused_because_it_can_only_be_a_clock_going_backwards() {
        val histogram = TierHistogram()

        assertFailsWith<IllegalArgumentException> {
            histogram.record(DAY, SamplingTier.VIGILANT, -1L)
        }
    }

    @Test
    fun a_zero_duration_is_accepted_and_changes_nothing() {
        val histogram = TierHistogram()
        histogram.record(DAY, SamplingTier.VIGILANT, 0L)

        assertEquals(0L, histogram.totalNanos)
        assertEquals(listOf(DAY), histogram.days, "the day still exists; it was simply empty")
    }

    @Test
    fun the_fraction_of_the_window_spent_in_a_tier() {
        val histogram = TierHistogram()
        histogram.record(DAY, SamplingTier.VIGILANT, 3 * hour)
        histogram.record(DAY, SamplingTier.DORMANT, hour)

        assertEquals(0.75, histogram.fractionIn(SamplingTier.VIGILANT), 1e-12)
        assertEquals(0.25, histogram.fractionIn(SamplingTier.DORMANT), 1e-12)
        assertEquals(0.0, histogram.fractionIn(SamplingTier.ARMED), 1e-12)
    }

    @Test
    fun an_empty_histogram_has_no_fractions_rather_than_a_division_by_zero() {
        assertEquals(0.0, TierHistogram().fractionIn(SamplingTier.VIGILANT), 1e-12)
    }

    @Test
    fun a_histogram_survives_a_round_trip_through_its_record() {
        val histogram = TierHistogram()
        histogram.record(DAY, SamplingTier.VIGILANT, 3 * hour)
        histogram.record(DAY, SamplingTier.ARMED, 5L)
        histogram.record(DAY + 1, SamplingTier.DORMANT, hour)

        val restored = TierHistogram.from(histogram.toRecord())

        assertEquals(histogram.days, restored.days)
        for (tier in SamplingTier.entries) {
            assertEquals(histogram.nanosIn(tier), restored.nanosIn(tier), "tier $tier")
        }
    }

    @Test
    fun a_persisted_tier_name_this_build_cannot_name_still_counts_towards_the_total() {
        val record = TierHistogramRecord(
            days = listOf(
                TierHistogramRecord.Day(
                    dayIndex = DAY,
                    nanosByTier = mapOf("VIGILANT" to hour, "HYPERVIGILANT" to hour),
                ),
            ),
        )

        val restored = TierHistogram.from(record)

        assertEquals(hour, restored.nanosIn(SamplingTier.VIGILANT))
        assertEquals(
            2 * hour,
            restored.totalNanos,
            "the unknown tier belongs to no tier this build knows, but the time was still spent",
        )
    }

    @Test
    fun restoring_re_applies_the_window_so_a_stale_file_cannot_widen_it() {
        val record = TierHistogramRecord(
            days = (0L until 30L).map {
                TierHistogramRecord.Day(DAY + it, mapOf("VIGILANT" to hour))
            },
        )

        val restored = TierHistogram.from(record)

        assertEquals(7, restored.days.size)
        assertEquals(7 * hour, restored.nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun a_shuffled_record_restores_to_the_same_seven_days_as_a_sorted_one() {
        val days = (0L until 30L).map { TierHistogramRecord.Day(DAY + it, mapOf("VIGILANT" to hour)) }

        val ascending = TierHistogram.from(TierHistogramRecord(days))
        val descending = TierHistogram.from(TierHistogramRecord(days.reversed()))
        val shuffled = TierHistogram.from(TierHistogramRecord(days.sortedBy { it.dayIndex % 7 }))

        assertEquals(ascending.days, descending.days)
        assertEquals(ascending.days, shuffled.days)
        assertEquals(7 * hour, shuffled.nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun the_record_of_an_empty_histogram_is_empty_and_restores_to_empty() {
        val restored = TierHistogram.from(TierHistogram().toRecord())

        assertTrue(restored.days.isEmpty())
        assertEquals(0L, restored.totalNanos)
    }

    private companion object {
        const val DAY = 20_000L
    }
}
