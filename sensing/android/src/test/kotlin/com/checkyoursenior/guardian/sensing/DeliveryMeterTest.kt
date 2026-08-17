package com.checkyoursenior.guardian.sensing

import org.junit.Assert.assertEquals
import org.junit.Test

private const val MS = 1_000_000L
private const val S = 1_000_000_000L

class DeliveryMeterTest {
    private val meter = DeliveryMeter()
    private val hundredHertz = 10 * MS

    @Test
    fun unbatched_delivery_is_one_wakeup_per_sample() {
        repeat(100) { meter.record(arrivalNanos = it * hundredHertz, expectedPeriodNanos = hundredHertz) }

        assertEquals(100L, meter.deliveries)
        assertEquals(100L, meter.samples)
        assertEquals(1f, meter.meanBatchSize, 0.001f)
    }

    @Test
    fun a_one_second_fifo_burst_is_one_wakeup_for_a_hundred_samples() {
        repeat(3) { burst ->
            val burstArrival = burst * S
            repeat(100) { meter.record(burstArrival + it * 1_000L, hundredHertz) }
        }

        assertEquals(3L, meter.deliveries)
        assertEquals(300L, meter.samples)
        assertEquals(100f, meter.meanBatchSize, 0.001f)
    }

    @Test
    fun the_boundary_scales_with_the_period_so_it_reads_correctly_at_two_kilohertz() {
        val twoKilohertz = 500_000L
        repeat(50) { meter.record(arrivalNanos = it * twoKilohertz, expectedPeriodNanos = twoKilohertz) }

        assertEquals(50L, meter.deliveries)
    }

    @Test
    fun min_and_max_include_the_batch_still_in_flight() {
        repeat(4) { meter.record(it * 1_000L, hundredHertz) }
        assertEquals(4, meter.minBatchSize)
        assertEquals(4, meter.maxBatchSize)

        repeat(9) { meter.record(1 * S + it * 1_000L, hundredHertz) }

        assertEquals(4, meter.minBatchSize)
        assertEquals(9, meter.maxBatchSize)
        assertEquals(2L, meter.deliveries)
    }

    @Test
    fun nothing_delivered_yet_reads_as_zero_rather_than_as_max_int() {
        assertEquals(0, meter.minBatchSize)
        assertEquals(0, meter.maxBatchSize)
        assertEquals(0f, meter.meanBatchSize, 0f)
    }

    @Test
    fun reset_clears_the_history_and_the_batch_in_flight() {
        repeat(20) { meter.record(it * 1_000L, hundredHertz) }

        meter.reset()

        assertEquals(0L, meter.deliveries)
        assertEquals(0L, meter.samples)
        assertEquals(0, meter.maxBatchSize)
    }
}
