package com.checkyoursenior.guardian.common

import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RunningStatsTest {
    @Test
    fun mean_and_variance_of_a_known_set() {
        val stats = RunningStats()
        listOf(2f, 4f, 4f, 4f, 5f, 5f, 7f, 9f).forEach(stats::add)

        assertEquals(5.0, stats.mean, 1e-9)
        assertEquals(4.0, stats.variance, 1e-9)
        assertEquals(2.0, stats.standardDeviation, 1e-9)
        assertEquals(8L, stats.count)
    }

    @Test
    fun stays_precise_when_the_mean_dwarfs_the_variance() {
        val stats = RunningStats()
        repeat(10_000) { i ->
            stats.add(1.0 + if (i % 2 == 0) 1e-4 else -1e-4)
        }

        assertEquals(1.0, stats.mean, 1e-12)
        assertEquals(1e-8, stats.variance, 1e-12)
    }

    @Test
    fun an_empty_set_has_no_mean_or_variance_to_report() {
        val stats = RunningStats()
        assertTrue(stats.mean.isNaN(), "an empty set reported a mean of ${stats.mean}")
        assertTrue(stats.variance.isNaN())
        assertTrue(stats.sampleVariance.isNaN())
        assertEquals(0L, stats.count)
    }

    @Test
    fun a_window_of_nothing_but_rejected_samples_is_still_unmeasurable() {
        val stats = RunningStats()
        repeat(10) { stats.add(Float.NaN) }

        assertTrue(stats.mean.isNaN(), "ten bad samples produced a mean of ${stats.mean}")
        assertEquals(0L, stats.count)
        assertEquals(10L, stats.rejectedCount)
    }

    @Test
    fun the_double_overload_rejects_NaN_exactly_like_the_float_one() {
        val stats = RunningStats()
        stats.add(1.0)
        stats.add(Double.NaN)
        stats.add(Double.POSITIVE_INFINITY)
        stats.add(3.0)

        assertEquals(2L, stats.count)
        assertEquals(2L, stats.rejectedCount)
        assertEquals(2.0, stats.mean, 1e-9)
    }

    @Test
    fun sample_variance_needs_two_points() {
        val stats = RunningStats()
        stats.add(3f)
        assertTrue(stats.sampleVariance.isNaN())
        assertEquals(0.0, stats.variance)
    }

    @Test
    fun NaN_and_infinity_are_rejected_not_absorbed() {
        val stats = RunningStats()
        stats.add(1f)
        stats.add(Float.NaN)
        stats.add(Float.POSITIVE_INFINITY)
        stats.add(3f)

        assertEquals(2L, stats.count)
        assertEquals(2L, stats.rejectedCount)
        assertEquals(2.0, stats.mean, 1e-9)
    }

    @Test
    fun reset_returns_it_to_the_empty_state() {
        val stats = RunningStats()
        stats.add(1f)
        stats.add(Float.NaN)
        stats.reset()

        assertEquals(0L, stats.count)
        assertEquals(0L, stats.rejectedCount)
        assertTrue(stats.mean.isNaN())
        assertTrue(stats.variance.isNaN())
    }
}

class EwmaTest {
    private val oneSecond = 1_000_000_000L

    @Test
    fun first_sample_initialises_rather_than_ramping_from_zero() {
        val ewma = Ewma(timeConstantNanos = 120 * oneSecond)
        assertTrue(!ewma.isInitialised)

        ewma.update(0, 1013.25f)
        assertEquals(1013.25f, ewma.value)
        assertTrue(ewma.isInitialised)
    }

    @Test
    fun a_step_reaches_63_percent_after_one_time_constant() {
        val tau = 10 * oneSecond
        val ewma = Ewma(tau)
        ewma.update(0, 0f)
        ewma.update(tau, 1f)

        assertEquals(0.632f, ewma.value, 1e-3f)
    }

    @Test
    fun behaviour_depends_on_elapsed_time_not_on_sample_count() {
        val tau = 5 * oneSecond
        val coarse = Ewma(tau).apply {
            update(0, 0f)
            update(oneSecond, 1f)
        }
        val fine = Ewma(tau).apply {
            update(0, 0f)
            repeat(10) { i -> update((i + 1) * oneSecond / 10, 1f) }
        }

        assertEquals(coarse.value, fine.value, 0.02f)
    }

    @Test
    fun a_repeated_timestamp_does_not_advance_the_filter() {
        val ewma = Ewma(oneSecond)
        ewma.update(0, 0f)
        ewma.update(oneSecond, 1f)
        val afterOneStep = ewma.value

        repeat(50) { ewma.update(oneSecond, 1f) }
        assertEquals(afterOneStep, ewma.value)
    }

    @Test
    fun NaN_input_leaves_the_estimate_alone() {
        val ewma = Ewma(oneSecond)
        ewma.update(0, 5f)
        ewma.update(oneSecond, Float.NaN)
        assertEquals(5f, ewma.value)
    }

    @Test
    fun rejects_a_nonsensical_time_constant() {
        assertFailsWith<IllegalArgumentException> { Ewma(0) }
    }
}

class GoertzelTest {
    @Test
    fun a_pure_tone_at_the_target_dominates_a_tone_away_from_it() {
        val rate = 100f
        val onTarget = Goertzel(targetHz = 25f, sampleRateHz = rate)
        val offTarget = Goertzel(targetHz = 5f, sampleRateHz = rate)

        repeat(400) { n ->
            val x = sin(2.0 * PI * 25.0 * n / rate).toFloat()
            onTarget.add(x)
            offTarget.add(x)
        }

        assertTrue(
            onTarget.magnitudeSquared > 100 * offTarget.magnitudeSquared,
            "25 Hz bin ${onTarget.magnitudeSquared} vs 5 Hz bin ${offTarget.magnitudeSquared}",
        )
    }

    @Test
    fun ringing_at_35_Hz_is_seen_by_the_35_Hz_bin() {
        val rate = 200f
        val bin = Goertzel(targetHz = 35f, sampleRateHz = rate)
        repeat(400) { n -> bin.add(sin(2.0 * PI * 35.0 * n / rate).toFloat()) }

        assertTrue(bin.normalisedEnergy > 0.8, "normalised energy ${bin.normalisedEnergy}")
    }

    @Test
    fun a_flat_signal_has_no_proportion_of_energy_anywhere() {
        val bin = Goertzel(targetHz = 25f, sampleRateHz = 100f)
        repeat(100) { bin.add(0f) }

        assertTrue(bin.normalisedEnergy.isNaN())
    }

    @Test
    fun an_untouched_bin_reports_unmeasurable() {
        val bin = Goertzel(targetHz = 0.25f, sampleRateHz = 100f)
        assertTrue(bin.magnitudeSquared.isNaN())
        assertTrue(bin.normalisedEnergy.isNaN())
    }

    @Test
    fun knows_when_its_target_is_above_Nyquist() {
        assertTrue(!Goertzel(targetHz = 35f, sampleRateHz = 50f).isResolvable)
        assertTrue(Goertzel(targetHz = 35f, sampleRateHz = 200f).isResolvable)
    }

    @Test
    fun a_pure_tone_on_the_target_accounts_for_essentially_all_the_energy() {
        val rate = 200f
        val bin = Goertzel(targetHz = 25f, sampleRateHz = rate)
        repeat(1_600) { n -> bin.add(sin(2.0 * PI * 25.0 * n / rate).toFloat()) }

        assertEquals(1.0, bin.normalisedEnergy, 0.05)
    }

    @Test
    fun broadband_noise_puts_little_energy_in_any_one_bin() {
        val rate = 200f
        val rng = java.util.Random(11)
        val bin = Goertzel(targetHz = 25f, sampleRateHz = rate)
        repeat(1_600) { bin.add(rng.nextGaussian().toFloat()) }

        assertTrue(bin.normalisedEnergy < 0.1, "noise concentrated ${bin.normalisedEnergy} in one bin")
    }

    @Test
    fun normalised_energy_stays_in_range() {
        val rate = 100f
        val bin = Goertzel(targetHz = 25f, sampleRateHz = rate)
        repeat(1_000) { n -> bin.add(sin(2.0 * PI * 25.0 * n / rate).toFloat()) }

        assertTrue(bin.normalisedEnergy in 0.0..1.0, "escaped 0..1: ${bin.normalisedEnergy}")
    }

    @Test
    fun NaN_samples_are_skipped_without_poisoning_the_bin() {
        val rate = 100f
        val bin = Goertzel(targetHz = 25f, sampleRateHz = rate)
        repeat(200) { n ->
            bin.add(if (n == 50) Float.NaN else sin(2.0 * PI * 25.0 * n / rate).toFloat())
        }

        assertTrue(!bin.magnitudeSquared.isNaN())
        assertEquals(199, bin.count)
    }

    @Test
    fun reset_clears_the_accumulators() {
        val bin = Goertzel(targetHz = 10f, sampleRateHz = 100f)
        repeat(50) { bin.add(1f) }
        bin.reset()

        assertEquals(0, bin.count)
        assertTrue(bin.magnitudeSquared.isNaN())
    }

    @Test
    fun rejects_nonsensical_construction() {
        assertFailsWith<IllegalArgumentException> { Goertzel(0f, 100f) }
        assertFailsWith<IllegalArgumentException> { Goertzel(10f, 0f) }
    }
}

class AutocorrelationTest {
    private fun walkingSignal(seconds: Double, cadenceHz: Double, rateHz: Double): FloatArray {
        val n = (seconds * rateHz).toInt()
        return FloatArray(n) { i ->
            val t = i / rateHz
            (sin(2 * PI * cadenceHz * t) + 0.5 * sin(4 * PI * cadenceHz * t)).toFloat()
        }
    }

    @Test
    fun finds_a_walking_cadence() {
        val rate = 100.0
        val signal = walkingSignal(seconds = 10.0, cadenceHz = 1.8, rateHz = rate)

        val result = Autocorrelation.dominantPeriod(
            samples = signal,
            count = signal.size,
            sampleRateHz = rate.toFloat(),
            minHz = 1.2f,
            maxHz = 3.0f,
        )

        assertTrue(result.isMeasurable)
        assertEquals(1.8f, result.frequencyHz, 0.15f)
        assertTrue(result.correlation > 0.3f, "correlation ${result.correlation}")
    }

    @Test
    fun white_noise_produces_a_weak_peak() {
        val rate = 100f
        val rng = java.util.Random(42)
        val noise = FloatArray(1_000) { rng.nextGaussian().toFloat() }

        val result = Autocorrelation.dominantPeriod(noise, noise.size, rate, 1.2f, 3.0f)

        assertTrue(result.isMeasurable)
        assertTrue(result.correlation < 0.3f, "noise correlated at ${result.correlation}")
    }

    @Test
    fun a_window_too_short_for_two_cycles_is_unmeasurable_not_zero() {
        val rate = 100f
        val short = FloatArray(50) { 0f }

        val result = Autocorrelation.dominantPeriod(short, short.size, rate, 1.2f, 3.0f)
        assertTrue(!result.isMeasurable)
    }

    @Test
    fun a_dead_still_signal_is_unmeasurable() {
        val flat = FloatArray(1_000) { 0f }
        val result = Autocorrelation.dominantPeriod(flat, flat.size, 100f, 1.2f, 3.0f)
        assertTrue(!result.isMeasurable)
    }

    @Test
    fun a_frequency_outside_the_band_is_not_reported_inside_it() {
        val rate = 100.0
        val fast = walkingSignal(seconds = 10.0, cadenceHz = 5.0, rateHz = rate)

        val result = Autocorrelation.dominantPeriod(fast, fast.size, rate.toFloat(), 1.2f, 3.0f)
        assertTrue(result.frequencyHz in 1.2f..3.0f, "escaped the band: ${result.frequencyHz}")
    }

    @Test
    fun rejects_a_nonsensical_band() {
        assertFailsWith<IllegalArgumentException> {
            Autocorrelation.dominantPeriod(FloatArray(100), 100, 100f, 3f, 1f)
        }
    }

    private fun tone(frequencyHz: Double, count: Int = GRID_SAMPLES): FloatArray =
        FloatArray(count) { i -> sin(2 * PI * frequencyHz * i / GRID_RATE_HZ).toFloat() }

    private fun correlationAt(samples: FloatArray, frequencyHz: Float): Float =
        Autocorrelation.correlationAt(samples, samples.size, GRID_RATE_HZ.toFloat(), frequencyHz)

    @Test
    fun a_tone_correlates_almost_perfectly_at_its_own_period() {
        assertEquals(1.0f, correlationAt(tone(5.0), 5.0f), 0.05f)
    }

    @Test
    fun CCR_007_a_tone_correlates_just_as_well_at_twice_its_period() {
        val road = tone(5.0)

        val atFundamental = correlationAt(road, 5.0f)
        val atSubHarmonic = correlationAt(road, 2.5f)

        assertEquals(1.0f, atSubHarmonic, 0.05f)
        assertTrue(
            atSubHarmonic >= atFundamental * 0.85f,
            "the sub-harmonic ($atSubHarmonic) should tie with the fundamental ($atFundamental); " +
                "if it does not, GaitDetector's veto rests on a difference that is not there",
        )
    }

    @Test
    fun a_tone_anticorrelates_at_half_its_period() {
        assertEquals(-1.0f, correlationAt(tone(5.0), 10.0f), 0.05f)
    }

    @Test
    fun a_window_too_short_for_two_cycles_is_unmeasurable() {
        val short = tone(1.2, count = 60)

        assertTrue(correlationAt(short, 1.2f).isNaN(), "60 samples answered ${correlationAt(short, 1.2f)}")
    }

    @Test
    fun a_frequency_that_is_not_a_frequency_is_unmeasurable() {
        val signal = tone(5.0)

        assertTrue(correlationAt(signal, 0f).isNaN(), "0 Hz answered")
        assertTrue(correlationAt(signal, -1f).isNaN(), "a negative rate answered")
        assertTrue(correlationAt(signal, Float.NaN).isNaN(), "NaN answered")
        assertTrue(correlationAt(signal, Float.POSITIVE_INFINITY).isNaN(), "infinity answered")
    }

    @Test
    fun a_flat_signal_has_no_correlation_to_report() {
        assertTrue(correlationAt(FloatArray(GRID_SAMPLES), 5.0f).isNaN(), "a flat line answered")
    }

    @Test
    fun empty_bins_are_skipped_rather_than_counted_as_silence() {
        val gappy = tone(5.0).also { for (i in it.indices step 7) it[i] = Float.NaN }

        assertEquals(1.0f, correlationAt(gappy, 5.0f), 0.1f)
    }

    private companion object {
        const val GRID_RATE_HZ = 50.0

        const val GRID_SAMPLES = 500
    }
}
