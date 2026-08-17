package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.HPA_PER_METRE
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import java.util.Random
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AltitudeAnalyzerTest {
    private val config = EngineConfig()
    private val second = 1_000_000_000L

    private fun newAnalyzer() = AltitudeAnalyzer(config)

    private fun AltitudeAnalyzer.feed(
        fromNanos: Long,
        toNanos: Long,
        rateHz: Int = 5,
        pressureAt: (Long) -> Float,
    ) {
        val step = second / rateHz
        var t = fromNanos
        while (t <= toNanos) {
            update(t, pressureAt(t))
            t += step
        }
    }

    private fun AltitudeAnalyzer.feed(samples: List<ImuSample>) {
        samples.filter { it.channel == SensorChannel.PRESSURE }
            .forEach { update(it.timestampNanos, it.v0) }
    }

    private fun step(base: Float, hPa: Float, atNanos: Long, overNanos: Long): (Long) -> Float = { t ->
        val fraction = ((t - (atNanos - overNanos / 2)).toDouble() / overNanos).coerceIn(0.0, 1.0)
        base + hPa * fraction.toFloat()
    }

    @Test
    fun vector_3_a_1p1_metre_drop_co_timed_with_impact_corroborates() {
        val restSeconds = 6.0
        val stream = signal(rateHz = 200, accelNoiseG = 0f, pressureRateHz = 5) {
            rest(restSeconds)
            freefall(millis = 320, minG = 0.45f)
            descend(metres = 1.1f, overMillis = 350)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 200)
            still(seconds = 10.0, noiseG = 0f, respirationG = 0.01f)
        }

        val analyzer = newAnalyzer()
        analyzer.feed(stream)

        val freefallStart = (restSeconds * 1e9).toLong()
        val impact = freefallStart + 320_000_000L + 350_000_000L + 74_000_000L
        val analysis = analyzer.analyse(freefallStart, impact)

        assertTrue(analysis.isMeasurable, "the barometer was present but read unmeasurable")
        assertEquals(1.1f * HPA_PER_METRE, analysis.pressureDeltaHpa, 0.02f)
        assertEquals(1.1f, analysis.altitudeDropM, 0.2f)
        assertTrue(
            analysis.pressureRateHpaPerS >= config.minPressureRateHpaPerS,
            "rate ${analysis.pressureRateHpaPerS} below the ${config.minPressureRateHpaPerS} gate",
        )
        assertTrue(
            abs(analysis.transitionLagNanos) <= config.maxPressureLagNanos,
            "transition lag ${analysis.transitionLagNanos} ns is not co-timed with the impact",
        )
        assertEquals(AltitudeGate.PASSED, analyzer.gate(analysis))
    }

    @Test
    fun vector_5_no_barometer_is_not_evaluated_rather_than_failed() {
        val analyzer = newAnalyzer()
        val analysis = analyzer.analyse(freefallStartNanos = 6 * second, impactNanos = 6 * second + 400_000_000L)

        assertTrue(analysis.pressureDeltaHpa.isNaN(), "delta was ${analysis.pressureDeltaHpa}")
        assertTrue(analysis.altitudeDropM.isNaN(), "drop was ${analysis.altitudeDropM}")
        assertTrue(analysis.pressureRateHpaPerS.isNaN(), "rate was ${analysis.pressureRateHpaPerS}")
        assertFalse(analysis.isMeasurable)
        assertEquals(AltitudeGate.NOT_EVALUATED, analyzer.gate(analysis))
    }

    @Test
    fun vector_8_an_elevator_descent_is_too_slow_to_pass_the_rate_gate() {
        val analyzer = newAnalyzer()
        val descentStart = 20 * second
        analyzer.feed(fromNanos = 0L, toNanos = 40 * second) { t ->
            val fraction = ((t - descentStart).toDouble() / (6 * second)).coerceIn(0.0, 1.0)
            1013.0f + 0.5f * fraction.toFloat()
        }

        val impact = descentStart + 3 * second
        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(
            analysis.pressureRateHpaPerS < config.minPressureRateHpaPerS,
            "a lift read ${analysis.pressureRateHpaPerS} hPa/s, at or above the gate",
        )
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun stairs_are_suppressed_by_the_drift_baseline_before_any_gate_sees_them() {
        val analyzer = newAnalyzer()
        val slopeHpaPerS = 0.04f
        analyzer.feed(fromNanos = 0L, toNanos = 300 * second) { t ->
            1013.0f + slopeHpaPerS * (t.toDouble() / second).toFloat()
        }

        val impact = 250 * second
        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        val rawDeltaOverTheSameSpan = slopeHpaPerS * ((impact + 4 * second) - (impact - 3 * second)) / second
        assertTrue(
            rawDeltaOverTheSameSpan >= config.minPressureDeltaHpa,
            "the test is not testing anything: raw delta $rawDeltaOverTheSameSpan is already under the gate",
        )
        assertTrue(
            analysis.pressureDeltaHpa < config.minPressureDeltaHpa,
            "a steady descent still read ${analysis.pressureDeltaHpa} hPa after detrending",
        )
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun the_rate_is_computed_on_the_smoothed_series_because_the_raw_one_is_pure_noise() {
        val random = Random(7)
        val sigma = 0.02f
        val readings = mutableListOf<Pair<Long, Float>>()
        var t = 0L
        while (t <= 60 * second) {
            readings += t to (1013.0f + (random.nextGaussian() * sigma).toFloat())
            t += second / 5
        }

        var maxRawSlope = 0f
        for (i in 1 until readings.size) {
            val dt = (readings[i].first - readings[i - 1].first).toDouble() / second
            val slope = abs(readings[i].second - readings[i - 1].second) / dt.toFloat()
            if (slope > maxRawSlope) maxRawSlope = slope
        }
        assertTrue(
            maxRawSlope > config.minPressureRateHpaPerS,
            "raw noise slope $maxRawSlope did not exceed the gate -- the premise of §5.2 is untested",
        )

        val analyzer = newAnalyzer()
        readings.forEach { (ts, p) -> analyzer.update(ts, p) }
        val impact = 40 * second
        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(
            analysis.pressureRateHpaPerS < config.minPressureRateHpaPerS,
            "smoothed noise still read ${analysis.pressureRateHpaPerS} hPa/s, at or above the gate",
        )
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun a_single_pressure_spike_does_not_manufacture_altitude() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        val spikeAt = impact + 3 * second
        analyzer.feed(fromNanos = 0L, toNanos = 60 * second) { t ->
            if (t == spikeAt) 1013.5f else 1013.0f
        }

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(
            abs(analysis.pressureDeltaHpa) < config.minPressureDeltaHpa,
            "one spike produced ${analysis.pressureDeltaHpa} hPa of apparent descent",
        )
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun a_pressure_step_inside_the_pre_window_fails_co_timing_though_the_delta_gate_passes() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        val stepAt = impact - 3_400_000_000L
        analyzer.feed(fromNanos = 0L, toNanos = 60 * second, pressureAt = step(1013.0f, 0.30f, stepAt, 350_000_000L))

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(
            analysis.pressureDeltaHpa >= config.minPressureDeltaHpa,
            "the test is not testing anything: delta ${analysis.pressureDeltaHpa} already fails the delta gate",
        )
        assertEquals(-3.4f, analysis.transitionLagNanos.toFloat() / second, 0.4f)
        assertTrue(
            abs(analysis.transitionLagNanos) > config.maxPressureLagNanos,
            "lag ${analysis.transitionLagNanos} ns was reported as co-timed",
        )
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun ascending_produces_a_negative_delta_and_never_corroborates() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        analyzer.feed(fromNanos = 0L, toNanos = 60 * second, pressureAt = step(1013.0f, -0.30f, impact, 350_000_000L))

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(analysis.pressureDeltaHpa < 0f, "ascending read ${analysis.pressureDeltaHpa}")
        assertTrue(analysis.altitudeDropM < 0f, "ascending read ${analysis.altitudeDropM} m of drop")
        assertEquals(AltitudeGate.FAILED, analyzer.gate(analysis))
    }

    @Test
    fun the_drift_baseline_does_not_eat_the_step_it_is_meant_to_sit_under() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        analyzer.feed(fromNanos = 0L, toNanos = 60 * second, pressureAt = step(1013.0f, 0.20f, impact, 350_000_000L))

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(
            analysis.pressureDeltaHpa > 0.20f * 0.9f,
            "the baseline absorbed the step: ${analysis.pressureDeltaHpa} of 0.20 hPa survived",
        )
        assertEquals(AltitudeGate.PASSED, analyzer.gate(analysis))
    }

    @Test
    fun an_empty_post_window_is_unmeasurable_not_zero() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        analyzer.feed(fromNanos = 0L, toNanos = impact) { 1013.0f }

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(analysis.pressureDeltaHpa.isNaN(), "an empty post window read ${analysis.pressureDeltaHpa}")
        assertEquals(AltitudeGate.NOT_EVALUATED, analyzer.gate(analysis))
    }

    @Test
    fun a_gap_across_the_pre_window_is_unmeasurable_not_zero() {
        val analyzer = newAnalyzer()
        val impact = 30 * second
        analyzer.feed(fromNanos = 0L, toNanos = impact - 6 * second) { 1013.0f }
        analyzer.feed(fromNanos = impact + second, toNanos = impact + 10 * second) { 1013.2f }

        val analysis = analyzer.analyse(freefallStartNanos = impact - 400_000_000L, impactNanos = impact)

        assertTrue(analysis.pressureDeltaHpa.isNaN(), "a gap read ${analysis.pressureDeltaHpa}")
        assertEquals(AltitudeGate.NOT_EVALUATED, analyzer.gate(analysis))
    }

    @Test
    fun batched_delivery_gives_an_identical_analysis_to_live_delivery() {
        val readings = mutableListOf<Pair<Long, Float>>()
        val impact = 30 * second
        val pressureAt = step(1013.0f, 0.25f, impact, 350_000_000L)
        var t = 0L
        while (t <= 60 * second) {
            readings += t to pressureAt(t)
            t += second / 5
        }

        val live = newAnalyzer().apply { readings.forEach { (ts, p) -> update(ts, p) } }
        val batched = newAnalyzer().apply {
            readings.chunked(5).forEach { burst -> burst.forEach { (ts, p) -> update(ts, p) } }
        }

        val freefallStart = impact - 400_000_000L
        assertEquals(live.analyse(freefallStart, impact), batched.analyse(freefallStart, impact))
    }
}
