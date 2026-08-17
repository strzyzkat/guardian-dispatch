package com.checkyoursenior.guardian.common

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MathXTest {
    @Test
    fun clamp_bounds_in_both_directions() {
        assertEquals(1f, MathX.clamp(5f, 0f, 1f))
        assertEquals(0f, MathX.clamp(-5f, 0f, 1f))
        assertEquals(0.4f, MathX.clamp(0.4f, 0f, 1f))
    }

    @Test
    fun ramp_is_zero_below_lo_and_one_above_hi() {
        assertEquals(0f, MathX.ramp(1.9f, 2.0f, 3.5f))
        assertEquals(0f, MathX.ramp(2.0f, 2.0f, 3.5f))
        assertEquals(1f, MathX.ramp(3.5f, 2.0f, 3.5f))
        assertEquals(1f, MathX.ramp(9.9f, 2.0f, 3.5f))
    }

    @Test
    fun ramp_interpolates_linearly_between_the_bounds() {
        assertEquals(0.5f, MathX.ramp(2.75f, 2.0f, 3.5f), 1e-6f)
        assertEquals(0.25f, MathX.ramp(2.375f, 2.0f, 3.5f), 1e-6f)
    }

    @Test
    fun ramp_of_an_unmeasurable_input_stays_unmeasurable() {
        assertTrue(MathX.ramp(Float.NaN, 2.0f, 3.5f).isNaN())
    }

    @Test
    fun ramp_survives_a_degenerate_band() {
        assertEquals(0f, MathX.ramp(1.9f, 2f, 2f))
        assertEquals(1f, MathX.ramp(2f, 2f, 2f))
        assertEquals(1f, MathX.ramp(2.1f, 2f, 2f))
    }

    @Test
    fun ramp_handles_an_inverted_band_without_producing_nonsense() {
        val r = MathX.ramp(2.5f, 3.5f, 2.0f)
        assertTrue(r in 0f..1f, "ramp escaped 0..1 for an inverted band: $r")
    }

    @Test
    fun ramp_over_nanoseconds_interpolates_between_the_bounds() {
        assertEquals(0.5f, MathX.ramp(21_000_000L, 12_000_000L, 30_000_000L), 1e-6f)
        assertEquals(0f, MathX.ramp(6_000_000L, 12_000_000L, 30_000_000L))
    }

    @Test
    fun ramp_cannot_tell_the_minus_one_sentinel_from_a_real_value_so_callers_must() {
        val unmeasurable = MathX.ramp(-1L, 6_000_000L, 30_000_000L)
        val genuinelyRigid = MathX.ramp(4_000_000L, 6_000_000L, 30_000_000L)

        assertEquals(0f, unmeasurable)
        assertEquals(unmeasurable, genuinelyRigid, "the sentinel is indistinguishable — by design")
    }

    @Test
    fun ramp_over_counts() {
        assertEquals(0f, MathX.ramp(1, 1f, 8f))
        assertEquals(1f, MathX.ramp(8, 1f, 8f))
        assertEquals(0.5f, MathX.ramp(4, 1f, 7f), 1e-6f)
    }

    @Test
    fun degrees_and_radians_round_trip() {
        assertEquals(180f, MathX.toDegrees(Math.PI.toFloat()), 1e-4f)
        assertEquals(Math.PI.toFloat() / 2f, MathX.toRadians(90f), 1e-6f)
    }

    @Test
    fun angle_between_is_symmetric_and_bounded() {
        val up = floatArrayOf(0f, 0f, 9.80665f)
        val flat = floatArrayOf(0f, 9.80665f, 0f)
        assertEquals(90f, MathX.angleBetweenDeg(up, flat), 1e-3f)
        assertEquals(
            MathX.angleBetweenDeg(up, flat),
            MathX.angleBetweenDeg(flat, up),
            1e-6f,
        )
        assertEquals(0f, MathX.angleBetweenDeg(up, up), 1e-3f)
        assertEquals(180f, MathX.angleBetweenDeg(up, floatArrayOf(0f, 0f, -9.80665f)), 1e-2f)
    }

    @Test
    fun angle_between_a_zero_vector_is_unmeasurable_not_zero() {
        assertTrue(MathX.angleBetweenDeg(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 1f)).isNaN())
    }

    @Test
    fun angle_between_clamps_a_dot_product_that_floats_past_one() {
        val a = floatArrayOf(0.577f, 0.577f, 0.577f)
        val b = floatArrayOf(0.577f, 0.577f, 0.577f)
        val angle = MathX.angleBetweenDeg(a, b)
        assertTrue(!angle.isNaN(), "near-parallel vectors produced NaN")
        assertEquals(0f, angle, 1e-2f)
    }
}
