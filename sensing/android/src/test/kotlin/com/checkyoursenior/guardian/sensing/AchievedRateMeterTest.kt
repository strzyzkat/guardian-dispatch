package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SensorChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievedRateMeterTest {
    private val meter = AchievedRateMeter()

    private fun feed(channel: SensorChannel, count: Int, periodNanos: Long, startNanos: Long = 0L) {
        for (i in 0 until count) meter.record(channel, startNanos + i * periodNanos)
    }

    @Test
    fun a_hundred_hertz_stream_measures_a_hundred_hertz() {
        feed(SensorChannel.ACCELEROMETER, count = 64, periodNanos = 10_000_000L)

        assertEquals(100f, meter.rateHz(SensorChannel.ACCELEROMETER), 0.01f)
    }

    @Test
    fun a_channel_with_no_completed_window_reads_nan_rather_than_zero() {
        assertTrue(meter.rateHz(SensorChannel.ACCELEROMETER).isNaN())

        feed(SensorChannel.ACCELEROMETER, count = 10, periodNanos = 10_000_000L)
        assertTrue(meter.rateHz(SensorChannel.ACCELEROMETER).isNaN())
    }

    @Test
    fun the_sample_cap_is_what_makes_a_three_second_armed_burst_measurable() {
        feed(SensorChannel.ACCELEROMETER, count = 64, periodNanos = 5_000_000L)

        assertEquals(200f, meter.rateHz(SensorChannel.ACCELEROMETER), 0.01f)
    }

    @Test
    fun a_slow_channel_closes_its_window_on_elapsed_time_rather_than_on_count() {
        feed(SensorChannel.PRESSURE, count = 6, periodNanos = 1_000_000_000L)

        assertEquals(1f, meter.rateHz(SensorChannel.PRESSURE), 0.01f)
    }

    @Test
    fun channels_are_measured_independently() {
        feed(SensorChannel.ACCELEROMETER, count = 64, periodNanos = 10_000_000L)
        feed(SensorChannel.PRESSURE, count = 6, periodNanos = 1_000_000_000L)

        assertEquals(100f, meter.rateHz(SensorChannel.ACCELEROMETER), 0.01f)
        assertEquals(1f, meter.rateHz(SensorChannel.PRESSURE), 0.01f)
    }

    @Test
    fun a_rate_that_halves_is_reported_as_halved_rather_than_averaged_forever() {
        feed(SensorChannel.ACCELEROMETER, count = 64, periodNanos = 5_000_000L)
        assertEquals(200f, meter.rateHz(SensorChannel.ACCELEROMETER), 0.01f)

        feed(
            SensorChannel.ACCELEROMETER,
            count = 64,
            periodNanos = 10_000_000L,
            startNanos = 64 * 5_000_000L,
        )

        assertEquals(100f, meter.rateHz(SensorChannel.ACCELEROMETER), 1f)
    }

    @Test
    fun reset_clears_the_measurement_as_well_as_the_window() {
        feed(SensorChannel.ACCELEROMETER, count = 64, periodNanos = 10_000_000L)

        meter.reset()

        assertTrue(meter.rateHz(SensorChannel.ACCELEROMETER).isNaN())
    }
}
