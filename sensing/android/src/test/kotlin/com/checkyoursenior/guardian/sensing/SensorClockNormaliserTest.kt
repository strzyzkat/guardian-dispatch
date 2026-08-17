package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.RingBuffer3f
import org.junit.Assert.assertEquals
import org.junit.Test

private const val MS = 1_000_000L
private const val S = 1_000_000_000L

class SensorClockNormaliserTest {
    private val normaliser = SensorClockNormaliser()

    private fun accel(sensorTs: Long, refNow: Long): Long =
        normaliser.normalise(SensorChannel.ACCELEROMETER, sensorTs, refNow)

    @Test
    fun an_uptime_based_sensor_clock_is_mapped_onto_elapsed_realtime() {
        val sleptNanos = 3_600 * S

        assertEquals(sleptNanos + 0L, accel(0L, sleptNanos))
        assertEquals(sleptNanos + 10 * MS, accel(10 * MS, sleptNanos + 10 * MS))
        assertEquals(sleptNanos, normaliser.offsetNanos)
    }

    @Test
    fun a_sensor_clock_already_in_the_reference_domain_is_left_alone() {
        assertEquals(500 * MS, accel(500 * MS, 500 * MS))
        assertEquals(510 * MS, accel(510 * MS, 510 * MS))
        assertEquals(0L, normaliser.offsetNanos)
    }

    @Test
    fun a_fifo_drain_keeps_its_intervals_because_the_offset_does_not_chase_the_arrivals() {
        val burstArrival = 5 * S
        val emitted = (0 until 100).map { i ->
            accel(sensorTs = i * 10 * MS, refNow = burstArrival + i * 1_000L)
        }

        for (i in 1 until emitted.size) {
            assertEquals("interval $i", 10 * MS, emitted[i] - emitted[i - 1])
        }
        assertEquals(5 * S, normaliser.offsetNanos)
        assertEquals(0L, normaliser.clockResyncCount)
    }

    @Test
    fun the_offset_never_moves_during_ordinary_operation() {
        accel(0L, 100 * MS)
        val established = normaliser.offsetNanos

        accel(10 * MS, 108 * MS)
        accel(20 * MS, 125 * MS)
        accel(30 * MS, 131 * MS)
        accel(1 * S, 1 * S + 40 * MS)

        assertEquals(established, normaliser.offsetNanos)
        assertEquals(0L, normaliser.clockResyncCount)
    }

    @Test
    fun ordinary_batching_is_never_mistaken_for_a_drifting_clock() {
        accel(0L, 0L)
        for (i in 1..90) {
            val burstEnd = i * S
            accel(burstEnd - 1 * S, burstEnd)
            accel(burstEnd, burstEnd)
        }

        assertEquals(0L, normaliser.clockResyncCount)
        assertEquals(0L, normaliser.offsetNanos)
    }

    @Test
    fun a_clock_that_falls_behind_is_adopted_only_after_a_full_epoch_of_agreement() {
        accel(0L, 0L)

        val wake = 300 * S
        accel(10 * MS, wake)
        assertEquals(0L, normaliser.clockResyncCount)

        accel(20 * MS, wake + SensorClockNormaliser.DEFAULT_EPOCH_NANOS)
        assertEquals(1L, normaliser.clockResyncCount)
        assertEquals(wake + SensorClockNormaliser.DEFAULT_EPOCH_NANOS - 20 * MS, normaliser.offsetNanos)
    }

    @Test
    fun timestamps_are_non_decreasing_per_channel_and_the_regressions_are_counted() {
        assertEquals(100 * MS, accel(100 * MS, 100 * MS))
        assertEquals(110 * MS, accel(110 * MS, 110 * MS))

        assertEquals(110 * MS, accel(105 * MS, 111 * MS))
        assertEquals(1L, normaliser.outOfOrderCount)
        assertEquals(115 * MS, accel(115 * MS, 115 * MS))
    }

    @Test
    fun the_ordering_promise_is_per_channel_not_global() {
        accel(100 * MS, 100 * MS)

        val pressure = normaliser.normalise(SensorChannel.PRESSURE, 40 * MS, 100 * MS)

        assertEquals(40 * MS, pressure)
        assertEquals(0L, normaliser.outOfOrderCount)
    }

    @Test
    fun the_clamp_is_why_the_engine_s_own_ordering_check_can_never_fire_on_this_path() {
        val buffer = RingBuffer3f(capacity = 8)
        val raw = longArrayOf(100 * MS, 90 * MS, 110 * MS, 95 * MS)

        for (t in raw) buffer.add(accel(t, 200 * MS), 0f, 0f, 0f)

        assertEquals("the device reordered two of four samples", 2L, normaliser.outOfOrderCount)
        assertEquals("and the engine downstream of the clamp saw none", 0, buffer.outOfOrderCount)
        assertEquals(0f, buffer.outOfOrderRatio, 0f)
    }

    @Test
    fun reset_forgets_the_offset_because_a_new_session_is_a_new_clock_domain() {
        accel(0L, 5 * S)
        assertEquals(5 * S, normaliser.offsetNanos)

        normaliser.reset()

        assertEquals(0L, normaliser.offsetNanos)
        assertEquals(0L, normaliser.outOfOrderCount)
        assertEquals(700 * MS, accel(300 * MS, 700 * MS))
    }
}
