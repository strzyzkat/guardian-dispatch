package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RotationAnalyzerTest {
    private val analyzer = RotationAnalyzer()

    private fun gyroBuffer(samples: List<ImuSample>): RingBuffer3f {
        val gyro = samples.filter { it.channel == SensorChannel.GYROSCOPE }
        val buf = RingBuffer3f(capacity = maxOf(gyro.size, 1))
        gyro.forEach { buf.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        return buf
    }

    @Test
    fun a_coherent_tilt_reports_its_total_angle_and_almost_no_axis_wander() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            tilt(degrees = 85f, overMillis = 400)
        }

        val analysis = analyzer.analyse(gyroBuffer(stream), 0L, 400_000_000L)

        assertEquals(85f, analysis.totalRotationDeg, 5f)
        assertEquals(3.71f, analysis.peakAngularRateRadS, 0.1f)
        assertTrue(analysis.axisWanderDeg < 1f, "coherent rotation wandered ${analysis.axisWanderDeg} deg")
    }

    @Test
    fun a_tumble_wanders_far_and_spins_fast() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            tumble(seconds = 0.6, peakRateRadS = 11f)
        }

        val analysis = analyzer.analyse(gyroBuffer(stream), 0L, 600_000_000L)

        assertTrue(
            analysis.peakAngularRateRadS > 10f,
            "tumble peaked at only ${analysis.peakAngularRateRadS} rad/s",
        )
        assertTrue(
            analysis.axisWanderDeg > 40f,
            "tumble axis wandered only ${analysis.axisWanderDeg} deg",
        )
    }

    @Test
    fun the_two_shapes_are_separable_on_wander_alone() {
        val tilt = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            tilt(degrees = 120f, overMillis = 600)
        }
        val tumble = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            tumble(seconds = 0.6, peakRateRadS = 11f)
        }

        val coherent = analyzer.analyse(gyroBuffer(tilt), 0L, 600_000_000L)
        val chaotic = analyzer.analyse(gyroBuffer(tumble), 0L, 600_000_000L)

        assertTrue(coherent.totalRotationDeg > 100f)
        assertTrue(chaotic.totalRotationDeg > 100f)
        assertTrue(
            chaotic.axisWanderDeg - coherent.axisWanderDeg > 40f,
            "wander separated the two by only ${chaotic.axisWanderDeg - coherent.axisWanderDeg} deg",
        )
    }

    @Test
    fun rotation_confined_to_the_end_of_the_window_still_has_a_measurable_axis() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 1.0)
            tilt(degrees = 85f, overMillis = 400)
        }

        val analysis = analyzer.analyse(gyroBuffer(stream), 0L, 1_400_000_000L)

        assertEquals(85f, analysis.totalRotationDeg, 5f)
        assertTrue(!analysis.axisWanderDeg.isNaN(), "the axis was undefined despite 85 deg of turn")
        assertTrue(analysis.axisWanderDeg < 1f, "a coherent tilt wandered ${analysis.axisWanderDeg} deg")
    }

    @Test
    fun no_gyroscope_reports_every_feature_unmeasurable() {
        val analysis = analyzer.analyse(null, 0L, 1_000_000_000L)

        assertTrue(analysis.peakAngularRateRadS.isNaN())
        assertTrue(analysis.totalRotationDeg.isNaN())
        assertTrue(analysis.axisWanderDeg.isNaN())
        assertFalse(analysis.isMeasurable)
    }

    @Test
    fun an_empty_window_reports_unmeasurable_rather_than_zero_rotation() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            tilt(degrees = 85f, overMillis = 400)
        }

        val analysis = analyzer.analyse(gyroBuffer(stream), 5_000_000_000L, 6_000_000_000L)

        assertTrue(analysis.peakAngularRateRadS.isNaN())
        assertTrue(analysis.totalRotationDeg.isNaN())
        assertTrue(analysis.axisWanderDeg.isNaN())
    }

    @Test
    fun a_still_device_has_a_measurable_rate_but_no_definable_axis() {
        val quiet = RingBuffer3f(capacity = 200)
        for (i in 0 until 200) {
            quiet.add(i * 5_000_000L, 0f, 0f, 0f)
        }

        val analysis = analyzer.analyse(quiet, 0L, 1_000_000_000L)

        assertEquals(0f, analysis.peakAngularRateRadS)
        assertEquals(0f, analysis.totalRotationDeg)
        assertTrue(analysis.axisWanderDeg.isNaN(), "a still device claimed a rotation axis")
    }

    @Test
    fun the_window_bounds_are_honoured() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 1.0)
            tilt(degrees = 90f, overMillis = 400)
            rest(seconds = 1.0)
        }
        val buffer = gyroBuffer(stream)

        val inside = analyzer.analyse(buffer, 1_000_000_000L, 1_400_000_000L)
        val before = analyzer.analyse(buffer, 0L, 900_000_000L)

        assertEquals(90f, inside.totalRotationDeg, 5f)
        assertEquals(0f, before.totalRotationDeg, 0.001f)
    }
}
