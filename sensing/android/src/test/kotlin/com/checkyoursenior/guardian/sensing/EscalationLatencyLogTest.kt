package com.checkyoursenior.guardian.sensing

import org.junit.Assert.assertEquals
import org.junit.Test

private const val MS = 1_000_000L

class EscalationLatencyLogTest {
    private val log = EscalationLatencyLog(capacity = 4)

    @Test
    fun nothing_measured_yet_reads_as_the_sentinel_not_as_zero() {
        assertEquals(EscalationLatencyLog.UNMEASURED, log.lastNanos)
        assertEquals(EscalationLatencyLog.UNMEASURED, log.percentile(0.95f))
    }

    @Test
    fun the_percentile_is_nearest_rank_over_the_retained_window() {
        listOf(10 * MS, 20 * MS, 30 * MS, 40 * MS).forEach(log::record)

        assertEquals(40 * MS, log.percentile(0.95f))
        assertEquals(20 * MS, log.percentile(0.5f))
        assertEquals(10 * MS, log.percentile(0f))
        assertEquals(4L, log.observed)
    }

    @Test
    fun the_ring_forgets_the_oldest_so_a_fixed_device_stops_looking_broken() {
        listOf(200 * MS, 200 * MS, 200 * MS, 200 * MS).forEach(log::record)
        assertEquals(200 * MS, log.percentile(0.95f))

        listOf(5 * MS, 6 * MS, 7 * MS, 8 * MS).forEach(log::record)

        assertEquals(8 * MS, log.percentile(0.95f))
        assertEquals(8L, log.observed)
    }

    @Test
    fun an_escalation_that_never_landed_is_counted_apart_from_the_slow_ones() {
        log.record(20 * MS)
        log.recordUnobserved()
        log.recordUnobserved()

        assertEquals(20 * MS, log.percentile(0.95f))
        assertEquals(1L, log.observed)
        assertEquals(2L, log.unobserved)
    }

    @Test
    fun reset_clears_both_counters_and_the_window() {
        log.record(20 * MS)
        log.recordUnobserved()

        log.reset()

        assertEquals(0L, log.observed)
        assertEquals(0L, log.unobserved)
        assertEquals(EscalationLatencyLog.UNMEASURED, log.percentile(0.95f))
    }
}
