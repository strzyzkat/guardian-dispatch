package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PostureAnalyzerTest {
    private val analyzer = PostureAnalyzer()
    private val config = EngineConfig()

    private fun buffer(samples: List<ImuSample>): RingBuffer3f {
        val accel = samples.filter { it.channel == SensorChannel.ACCELEROMETER }
        val buf = RingBuffer3f(capacity = maxOf(accel.size, 1))
        accel.forEach { buf.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        return buf
    }

    private val second = 1_000_000_000L

    @Test
    fun vector_3_a_fall_that_ends_horizontal_shows_a_large_posture_change() {
        val restSeconds = 4.0
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(restSeconds)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            still(seconds = 5.0, noiseG = 0f)
        }

        val freefallStart = (restSeconds * 1e9).toLong()
        val impact = freefallStart + 320_000_000L + 25_000_000L

        val angle = analyzer.analyse(buffer(stream), freefallStart, impact)
        assertTrue(!angle.isNaN(), "posture was unmeasurable")
        assertEquals(85f, angle, 8f)
        assertTrue(angle >= config.minPostureChangeDeg, "below the ${config.minPostureChangeDeg} degree gate")
    }

    @Test
    fun a_phone_that_stays_flat_shows_essentially_no_posture_change() {
        val restSeconds = 4.0
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(restSeconds)
            freefall(millis = 200, minG = 0.5f)
            impact(peakG = 3f, pulseMillis = 40, tailMillis = 100)
            still(seconds = 5.0, noiseG = 0f)
        }

        val freefallStart = (restSeconds * 1e9).toLong()
        val impact = freefallStart + 200_000_000L + 20_000_000L

        val angle = analyzer.analyse(buffer(stream), freefallStart, impact)
        assertTrue(angle < config.minPostureChangeDeg, "a flat phone reported $angle degrees")
    }

    @Test
    fun the_post_window_excludes_the_impact_transient() {
        val restSeconds = 4.0
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(restSeconds)
            freefall(millis = 300, minG = 0.45f)
            impact(peakG = 8f, pulseMillis = 30, tailMillis = 100)
            tilt(degrees = 90f, overMillis = 300)
            still(seconds = 5.0, noiseG = 0f)
        }

        val freefallStart = (restSeconds * 1e9).toLong()
        val impact = freefallStart + 300_000_000L + 15_000_000L

        val angle = analyzer.analyse(buffer(stream), freefallStart, impact)
        assertEquals(90f, angle, 10f)
    }

    @Test
    fun an_empty_pre_window_is_unmeasurable_not_zero() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(0.2)
            impact(peakG = 4f, pulseMillis = 50)
            still(seconds = 4.0, noiseG = 0f)
        }

        val angle = analyzer.analyse(buffer(stream), freefallStartNanos = 0L, impactNanos = 250_000_000L)
        assertTrue(angle.isNaN(), "an empty pre-window reported $angle degrees")
    }

    @Test
    fun an_empty_post_window_is_unmeasurable_not_zero() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(5.0)
        }

        val angle = analyzer.analyse(
            accel = buffer(stream),
            freefallStartNanos = 4 * second,
            impactNanos = 10 * second,
        )
        assertTrue(angle.isNaN(), "an empty post-window reported $angle degrees")
    }

    @Test
    fun a_window_that_is_not_plausibly_gravity_is_unmeasurable() {
        val buf = RingBuffer3f(capacity = 4_000)
        val step = 5_000_000L
        var t = 0L
        while (t < 6 * second) {
            buf.add(t, 0f, 0f, 0.02f)
            t += step
        }

        val angle = analyzer.analyse(buf, freefallStartNanos = 4 * second, impactNanos = (4.5 * 1e9).toLong())
        assertTrue(angle.isNaN(), "a meaningless mean vector produced $angle degrees")
    }

    @Test
    fun the_angle_is_symmetric_and_never_negative() {
        val restSeconds = 4.0
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(restSeconds)
            freefall(millis = 300, minG = 0.45f)
            impact(peakG = 4f, pulseMillis = 50, tailMillis = 100)
            tilt(degrees = 120f, overMillis = 400)
            still(seconds = 5.0, noiseG = 0f)
        }

        val freefallStart = (restSeconds * 1e9).toLong()
        val angle = analyzer.analyse(buffer(stream), freefallStart, freefallStart + 320_000_000L)

        assertTrue(angle >= 0f, "negative angle $angle")
        assertTrue(angle <= 180f, "angle above 180: $angle")
    }
}
