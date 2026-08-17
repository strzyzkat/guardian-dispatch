package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GaitDetectorTest {
    private val detector = GaitDetector()
    private val second = 1_000_000_000L

    private fun buffer(samples: List<ImuSample>): RingBuffer3f {
        val accel = samples.filter { it.channel == SensorChannel.ACCELEROMETER }
        val buf = RingBuffer3f(capacity = maxOf(accel.size, 1))
        accel.forEach { buf.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        return buf
    }

    @Test
    fun walking_before_the_fall_is_detected_at_the_right_cadence() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 12.0, cadenceHz = 1.8)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertTrue(analysis.detected, "walking read as $analysis")
        assertEquals(1.8f, analysis.cadenceHz, 0.15f)
        assertTrue(analysis.correlation > 0.5f, "correlation was only ${analysis.correlation}")
    }

    @Test
    fun a_phone_at_rest_on_a_table_shows_no_gait() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            rest(seconds = 12.0)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertFalse(analysis.detected, "a phone on a table read as $analysis")
    }

    @Test
    fun sensor_noise_alone_never_correlates_into_a_cadence() {
        val stream = signal(rateHz = 100, withBarometer = false, accelNoiseG = 0.02f, seed = 99) {
            rest(seconds = 12.0, noiseG = 0.02f)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertFalse(analysis.detected, "noise read as gait: $analysis")
    }

    @Test
    fun a_single_thump_is_not_a_cadence() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            rest(seconds = 6.0)
            impact(peakG = 5f, pulseMillis = 60)
            rest(seconds = 5.0)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertFalse(analysis.detected, "one thump read as gait: $analysis")
    }

    @Test
    fun a_slow_walker_at_the_bottom_of_the_band_is_still_gait() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 14.0, cadenceHz = 1.25)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 14 * second)

        assertTrue(analysis.detected, "a 1.25 Hz walker read as $analysis")
        assertEquals(1.25f, analysis.cadenceHz, 0.15f)
    }

    @Test
    fun a_runner_reads_as_gait_at_the_stride_subharmonic_and_that_is_correct() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 14.0, cadenceHz = 3.5, amplitudeG = 0.8f)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 14 * second)

        assertTrue(analysis.detected, "a runner read as $analysis")
        assertEquals(1.75f, analysis.cadenceHz, 0.2f)
    }

    @Test
    fun a_perfectly_periodic_vibration_too_small_to_be_a_person_is_rejected_on_amplitude() {
        val stream = signal(rateHz = 100, withBarometer = false, accelNoiseG = 0f) {
            gait(seconds = 14.0, cadenceHz = 2.0, amplitudeG = 0.01f)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 14 * second)

        assertTrue(
            analysis.correlation >= 0.9f,
            "the test is not testing anything: correlation ${analysis.correlation} would have failed anyway",
        )
        assertFalse(analysis.detected, "a 0.01 g vibration read as walking: $analysis")
    }

    @Test
    fun the_window_ends_at_the_episode_start_and_never_looks_forward() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            rest(seconds = 10.0)
            gait(seconds = 12.0, cadenceHz = 1.8)
        }
        val buf = buffer(stream)

        val beforeTheWalk = detector.analyse(buf, episodeStartNanos = 10 * second)
        val afterTheWalk = detector.analyse(buf, episodeStartNanos = 21 * second)

        assertFalse(beforeTheWalk.detected, "the window looked forward: $beforeTheWalk")
        assertTrue(afterTheWalk.detected, "the same walk read as $afterTheWalk when it is in the window")
    }

    @Test
    fun the_cadence_does_not_depend_on_the_delivery_rate() {
        val at100 = detector.analyse(
            buffer(signal(rateHz = 100, withBarometer = false) { gait(seconds = 14.0, cadenceHz = 2.1) }),
            episodeStartNanos = 14 * second,
        )
        val at200 = detector.analyse(
            buffer(signal(rateHz = 200, withBarometer = false) { gait(seconds = 14.0, cadenceHz = 2.1) }),
            episodeStartNanos = 14 * second,
        )

        assertTrue(at100.detected && at200.detected, "$at100 vs $at200")
        assertTrue(
            abs(at100.cadenceHz - at200.cadenceHz) < 0.05f,
            "100 Hz read ${at100.cadenceHz} Hz, 200 Hz read ${at200.cadenceHz} Hz",
        )
    }

    @Test
    fun timestamp_jitter_does_not_move_the_cadence() {
        val clean = detector.analyse(
            buffer(signal(rateHz = 100, withBarometer = false) { gait(seconds = 14.0, cadenceHz = 1.9) }),
            episodeStartNanos = 14 * second,
        )
        val jittered = detector.analyse(
            buffer(
                signal(rateHz = 100, withBarometer = false, jitterNanos = 3_000_000L) {
                    gait(seconds = 14.0, cadenceHz = 1.9)
                },
            ),
            episodeStartNanos = 14 * second,
        )

        assertTrue(jittered.detected, "jitter destroyed the cadence: $jittered")
        assertEquals(clean.cadenceHz, jittered.cadenceHz, 0.05f)
    }

    @Test
    fun a_window_with_too_little_data_is_unmeasurable_and_therefore_reports_no_gait() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            rest(seconds = 1.0)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = second)

        assertFalse(analysis.isMeasurable, "1 s of history reported a cadence: $analysis")
        assertFalse(analysis.detected)
        assertTrue(analysis.cadenceHz.isNaN(), "cadence was ${analysis.cadenceHz}")
    }

    @Test
    fun a_stream_that_stalls_for_most_of_the_window_is_unmeasurable() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 2.0, cadenceHz = 1.8)
            gap(millis = 9_000)
            rest(seconds = 0.5)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = (11.5 * 1e9).toLong())

        assertFalse(analysis.isMeasurable, "a 9 s stall still produced $analysis")
    }

    @Test
    fun CCR_007_road_vibration_at_five_hertz_is_not_walking() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 12.0, cadenceHz = 5.0, amplitudeG = 0.20f)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertFalse(analysis.detected, "a car read as $analysis")
        assertEquals(5.0f, analysis.fundamentalHz, 0.3f, "the fundamental was misread: $analysis")
    }

    @Test
    fun CCR_007_a_runner_survives_the_veto_that_stops_the_car() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 14.0, cadenceHz = 3.5, amplitudeG = 0.8f)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 14 * second)

        assertTrue(analysis.detected, "a runner read as $analysis")
        assertEquals(1.75f, analysis.cadenceHz, 0.2f)
        assertEquals(3.5f, analysis.fundamentalHz, 0.3f, "the veto did not find the step rate: $analysis")
    }

    @Test
    fun CCR_007_a_walker_is_his_own_fundamental() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 12.0, cadenceHz = 2.0)
        }

        val analysis = detector.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertTrue(analysis.detected, "a 2 Hz walker read as $analysis")
        assertEquals(analysis.cadenceHz, analysis.fundamentalHz, 0.01f, "the walker was promoted: $analysis")
    }

    @Test
    fun CCR_007_the_step_ceiling_is_the_only_thing_rejecting_the_car() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            gait(seconds = 12.0, cadenceHz = 5.0, amplitudeG = 0.20f)
        }
        val permissive = GaitDetector(maxStepHz = 6.0f)

        val analysis = permissive.analyse(buffer(stream), episodeStartNanos = 12 * second)

        assertTrue(
            analysis.detected,
            "with the ceiling above 5 Hz the car should pass every other criterion, but read as $analysis",
        )
    }
}
