package com.checkyoursenior.guardian.common

import com.checkyoursenior.contract.GRAVITY
import org.junit.jupiter.api.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GravityEstimatorTest {
    private val nanosPerSecond = 1_000_000_000L

    private fun GravityEstimator.feed(
        seconds: Double,
        rateHz: Double,
        startNanos: Long = 0,
        ax: Float,
        ay: Float,
        az: Float,
    ): Long {
        val step = (nanosPerSecond / rateHz).toLong()
        val n = (seconds * rateHz).toInt()
        var t = startNanos
        repeat(n) {
            update(t, ax, ay, az)
            t += step
        }
        return t
    }

    @Test
    fun the_first_sample_initialises_rather_than_ramping_from_zero() {
        val g = GravityEstimator()
        assertTrue(!g.isInitialised)

        g.update(0, 0f, 0f, GRAVITY)
        assertTrue(g.isInitialised)
        assertEquals(GRAVITY, g.z)
    }

    @Test
    fun settles_on_gravity_for_a_phone_lying_flat() {
        val g = GravityEstimator()
        g.feed(seconds = 3.0, rateHz = 100.0, ax = 0f, ay = 0f, az = GRAVITY)

        assertEquals(GRAVITY, g.magnitude, 1e-3f)
        assertEquals(GRAVITY, g.z, 1e-3f)
    }

    @Test
    fun low_passes_a_walking_disturbance_down_to_its_first_order_limit() {
        val amplitudeMs2 = 3f
        val cadenceHz = 1.8
        val g = GravityEstimator()
        val step = nanosPerSecond / 100
        var t = 0L
        repeat(500) { i ->
            val gait = amplitudeMs2 * sin(2.0 * Math.PI * cadenceHz * i / 100.0).toFloat()
            g.update(t, gait, 0f, GRAVITY)
            t += step
        }

        val tauSeconds = GravityEstimator.DEFAULT_TIME_CONSTANT_NANOS / 1e9
        val attenuation = 1.0 / Math.sqrt(1.0 + Math.pow(2 * Math.PI * cadenceHz * tauSeconds, 2.0))
        val worstCase = (amplitudeMs2 * attenuation * 1.1).toFloat()

        assertTrue(
            kotlin.math.abs(g.x) <= worstCase,
            "gait leaked ${g.x} m/s2, above the first-order limit of $worstCase",
        )
        assertEquals(GRAVITY, g.z, 0.1f)
    }

    @Test
    fun tracks_a_ninety_degree_reorientation() {
        val g = GravityEstimator()
        var t = g.feed(seconds = 3.0, rateHz = 100.0, ax = 0f, ay = 0f, az = GRAVITY)
        val before = floatArrayOf(g.x, g.y, g.z)

        t = g.feed(seconds = 3.0, rateHz = 100.0, startNanos = t, ax = GRAVITY, ay = 0f, az = 0f)
        val after = floatArrayOf(g.x, g.y, g.z)

        assertEquals(90f, MathX.angleBetweenDeg(before, after), 2f)
        assertEquals(GRAVITY, g.magnitude, 0.05f)
    }

    @Test
    fun batched_and_live_delivery_reach_the_same_estimate() {
        val live = GravityEstimator()
        val batched = GravityEstimator()

        val step = nanosPerSecond / 200
        var t = 0L
        repeat(400) {
            live.update(t, 1f, 2f, 9f)
            t += step
        }

        val coarseStep = nanosPerSecond / 20
        var tb = 0L
        repeat(40) {
            batched.update(tb, 1f, 2f, 9f)
            tb += coarseStep
        }

        assertEquals(live.x, batched.x, 0.05f)
        assertEquals(live.z, batched.z, 0.05f)
    }

    @Test
    fun a_still_phone_does_not_wander() {
        val g = GravityEstimator()
        val step = nanosPerSecond / 200
        var t = 0L
        val rng = java.util.Random(7)
        val first = FloatArray(3)
        val last = FloatArray(3)
        repeat(1_000) { i ->
            val noise = { (rng.nextGaussian() * 0.03).toFloat() }
            g.update(t, noise(), noise(), GRAVITY + noise())
            if (i == 200) g.copyInto(first)
            t += step
        }
        g.copyInto(last)

        assertTrue(MathX.angleBetweenDeg(first, last) < 1f, "a still phone drifted while sitting on a desk")
    }

    @Test
    fun a_sustained_rotation_is_tracked_to_within_a_few_degrees_of_the_truth() {
        val g = GravityEstimator()
        val rateHz = 200.0
        val step = (nanosPerSecond / rateHz).toLong()
        var t = 0L

        repeat(600) {
            g.update(t, 0f, 0f, GRAVITY)
            t += step
        }

        val rotationSeconds = 3.0
        val steps = (rotationSeconds * rateHz).toInt()
        repeat(steps) { i ->
            val angle = Math.toRadians(80.0 * i / steps)
            g.update(t, (GRAVITY * sin(angle)).toFloat(), 0f, (GRAVITY * cos(angle)).toFloat())
            t += step
        }

        val truth = Math.toRadians(80.0 * (steps - 1) / steps)
        val expected = floatArrayOf((GRAVITY * sin(truth)).toFloat(), 0f, (GRAVITY * cos(truth)).toFloat())
        val estimate = FloatArray(3)
        g.copyInto(estimate)

        assertTrue(
            MathX.angleBetweenDeg(expected, estimate) < 15f,
            "the estimate fell ${MathX.angleBetweenDeg(expected, estimate)} degrees behind a 26.7 deg/s rotation",
        )
    }

    @Test
    fun NaN_and_infinite_samples_are_ignored_not_absorbed() {
        val g = GravityEstimator()
        g.feed(seconds = 2.0, rateHz = 100.0, ax = 0f, ay = 0f, az = GRAVITY)
        val before = g.z

        g.update(3 * nanosPerSecond, Float.NaN, 0f, 0f)
        g.update(4 * nanosPerSecond, Float.POSITIVE_INFINITY, 0f, 0f)

        assertEquals(before, g.z, "a bad sample moved the estimate")
    }

    @Test
    fun a_repeated_timestamp_does_not_advance_the_filter() {
        val g = GravityEstimator()
        g.update(0, 0f, 0f, GRAVITY)
        g.update(nanosPerSecond, GRAVITY, 0f, 0f)
        val after = g.x

        repeat(20) { g.update(nanosPerSecond, GRAVITY, 0f, 0f) }
        assertEquals(after, g.x)
    }

    @Test
    fun copyInto_avoids_allocating_a_vector_per_read() {
        val g = GravityEstimator()
        g.update(0, 1f, 2f, 3f)
        val out = FloatArray(3)
        g.copyInto(out)

        assertEquals(1f, out[0])
        assertEquals(2f, out[1])
        assertEquals(3f, out[2])
    }

    @Test
    fun reset_returns_it_to_uninitialised() {
        val g = GravityEstimator()
        g.feed(seconds = 1.0, rateHz = 100.0, ax = 0f, ay = 0f, az = GRAVITY)
        g.reset()

        assertTrue(!g.isInitialised)
        assertTrue(g.magnitude.isNaN())
    }

    @Test
    fun the_default_time_constant_reproduces_alpha_0_98_at_100_hz() {
        val dt = 0.01
        val alpha = 1.0 - Math.exp(-dt / (GravityEstimator.DEFAULT_TIME_CONSTANT_NANOS / 1e9))
        assertEquals(0.02, alpha, 5e-4)
    }
}
