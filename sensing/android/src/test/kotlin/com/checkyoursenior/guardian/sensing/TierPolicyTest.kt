package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TierPolicyTest {
    private val request = SensorRequest()

    private fun registrations(
        tier: SamplingTier,
        profile: com.checkyoursenior.contract.DeviceSensorProfile = TestProfiles.WITH_STEP_DETECTOR,
        request: SensorRequest = this.request,
    ): Map<SensorChannel, ChannelRegistration> =
        TierPolicy.registrationsFor(tier, request, profile).associateBy { it.channel }

    @Test
    fun the_gyroscope_is_off_in_every_tier_but_armed() {
        assertNull(registrations(SamplingTier.VIGILANT)[SensorChannel.GYROSCOPE])
        assertNull(registrations(SamplingTier.DORMANT)[SensorChannel.GYROSCOPE])
        assertTrue(registrations(SamplingTier.ARMED).containsKey(SensorChannel.GYROSCOPE))
    }

    @Test
    fun vigilant_asks_for_a_hundred_hertz_batched_into_the_full_second() {
        val accel = registrations(SamplingTier.VIGILANT).getValue(SensorChannel.ACCELEROMETER)

        assertEquals(10_000, accel.samplingPeriodUs)
        assertEquals(1_000_000, accel.maxReportLatencyUs)
    }

    @Test
    fun the_barometer_runs_at_one_hertz_vigilant_and_five_hertz_armed() {
        assertEquals(
            1_000_000,
            registrations(SamplingTier.VIGILANT).getValue(SensorChannel.PRESSURE).samplingPeriodUs,
        )
        assertEquals(
            200_000,
            registrations(SamplingTier.ARMED).getValue(SensorChannel.PRESSURE).samplingPeriodUs,
        )
    }

    @Test
    fun the_step_detector_rides_along_on_the_same_batch_so_it_costs_no_extra_wakeup() {
        val steps = registrations(SamplingTier.VIGILANT).getValue(SensorChannel.STEP_DETECTOR)
        val accel = registrations(SamplingTier.VIGILANT).getValue(SensorChannel.ACCELEROMETER)

        assertEquals(accel.maxReportLatencyUs, steps.maxReportLatencyUs)
        assertEquals(0, steps.samplingPeriodUs)
    }

    @Test
    fun armed_takes_the_fastest_rate_the_device_has_and_refuses_to_batch() {
        val armed = registrations(SamplingTier.ARMED)

        for (channel in listOf(SensorChannel.ACCELEROMETER, SensorChannel.GYROSCOPE, SensorChannel.PRESSURE)) {
            assertEquals(
                "$channel must not batch in ARMED",
                0,
                armed.getValue(channel).maxReportLatencyUs,
            )
        }
        assertEquals(0, armed.getValue(SensorChannel.ACCELEROMETER).samplingPeriodUs)
        assertEquals(0, armed.getValue(SensorChannel.GYROSCOPE).samplingPeriodUs)
    }

    @Test
    fun an_explicit_armed_rate_is_honoured_rather_than_rounded_to_fastest() {
        val armed = registrations(SamplingTier.ARMED, request = SensorRequest(armedRateHz = 400))

        assertEquals(2_500, armed.getValue(SensorChannel.ACCELEROMETER).samplingPeriodUs)
        assertEquals(2_500, armed.getValue(SensorChannel.GYROSCOPE).samplingPeriodUs)
    }

    @Test
    fun dormant_leaves_nothing_but_the_barometer_running() {
        val dormant = registrations(SamplingTier.DORMANT)

        assertEquals(setOf(SensorChannel.PRESSURE), dormant.keys)
        assertEquals(5_000_000, dormant.getValue(SensorChannel.PRESSURE).samplingPeriodUs)
    }

    @Test
    fun a_device_with_no_hardware_fifo_drops_to_fifty_hertz_unbatched() {
        val vigilant = registrations(SamplingTier.VIGILANT, TestProfiles.NO_FIFO)
        val accel = vigilant.getValue(SensorChannel.ACCELEROMETER)

        assertEquals(20_000, accel.samplingPeriodUs)
        assertEquals(0, accel.maxReportLatencyUs)
        assertEquals(
            0,
            registrations(SamplingTier.ARMED, TestProfiles.NO_FIFO)
                .getValue(SensorChannel.ACCELEROMETER).samplingPeriodUs,
        )
    }

    @Test
    fun a_channel_the_device_lacks_is_absent_rather_than_registered() {
        assertNull(registrations(SamplingTier.VIGILANT, TestProfiles.NO_BAROMETER)[SensorChannel.PRESSURE])
        assertNull(registrations(SamplingTier.ARMED, TestProfiles.NO_GYROSCOPE)[SensorChannel.GYROSCOPE])
        assertEquals(
            emptyMap<SensorChannel, ChannelRegistration>(),
            registrations(SamplingTier.DORMANT, TestProfiles.NO_BAROMETER),
        )
        assertTrue(
            registrations(SamplingTier.VIGILANT, TestProfiles.NO_BAROMETER)
                .containsKey(SensorChannel.ACCELEROMETER),
        )
    }

    @Test
    fun batching_is_available_exactly_when_the_accelerometer_has_a_fifo() {
        assertTrue(TierPolicy.batchingAvailable(TestProfiles.FULL))
        assertTrue(!TierPolicy.batchingAvailable(TestProfiles.NO_FIFO))
        assertTrue(!TierPolicy.batchingAvailable(TestProfiles.NO_ACCELEROMETER))
    }

    @Test
    fun a_shorter_report_latency_is_passed_through_rather_than_clamped_to_the_default() {
        val vigilant = registrations(
            SamplingTier.VIGILANT,
            request = SensorRequest(vigilantMaxReportLatencyNanos = 250_000_000L),
        )

        assertEquals(250_000, vigilant.getValue(SensorChannel.ACCELEROMETER).maxReportLatencyUs)
    }
}
