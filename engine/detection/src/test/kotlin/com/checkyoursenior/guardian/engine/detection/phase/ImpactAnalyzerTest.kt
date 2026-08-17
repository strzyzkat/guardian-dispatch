package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImpactAnalyzerTest {
    private val config = EngineConfig()
    private val analyzer = ImpactAnalyzer(config)

    private val accelSpec = SensorSpec(
        channel = SensorChannel.ACCELEROMETER,
        maxRange = 156.9f,
        resolution = 0.0048f,
        maxRateHz = 200f,
    )

    private fun buffer(samples: List<ImuSample>): RingBuffer3f {
        val accel = samples.filter { it.channel == SensorChannel.ACCELEROMETER }
        val buf = RingBuffer3f(capacity = maxOf(accel.size, 1))
        accel.forEach { buf.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        return buf
    }

    private fun freefallEndNanos(restSeconds: Double, freefallMillis: Long): Long =
        ((restSeconds * 1e9) + freefallMillis * 1e6).toLong()

    @Test
    fun a_human_impact_is_found_with_a_broad_pulse() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        val result = analyzer.analyse(
            accel = buffer(stream),
            searchFromNanos = freefallEndNanos(1.0, 320),
            spec = accelSpec,
            achievedRateHz = 400f,
        )

        assertTrue(result.isFound)
        assertEquals(4.2f, result.peakG, 0.15f)
        assertEquals(58.0, result.pulseWidthNanos / 1e6, 8.0)
        assertEquals(0, result.saturatedSampleCount, "a body cannot deliver full-scale g")
        assertEquals(0, result.reboundPeakCount, "a body does not bounce")
    }

    @Test
    fun vector_2_a_rigid_drop_has_a_needle_thin_pulse_and_rebounds() {
        val stream = signal(rateHz = 1_000, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 452, minG = 0.05f)
            impact(
                peakG = 30f,
                pulseMillis = 2,
                reboundPeaks = 2,
                ringingHz = 35.0,
                ringingAmplitudeG = 2f,
            )
        }
        val result = analyzer.analyse(
            accel = buffer(stream),
            searchFromNanos = freefallEndNanos(0.5, 452),
            spec = accelSpec,
            achievedRateHz = 1_000f,
        )

        assertTrue(result.isFound)
        assertTrue(
            result.pulseWidthNanos < config.scoring.rigidPulseNanos,
            "pulse ${result.pulseWidthNanos / 1e6} ms is not rigid-body narrow",
        )
        assertEquals(2, result.reboundPeakCount)
        assertTrue(result.jerk > 1e4f, "jerk ${result.jerk} m/s3 is too low for a rigid collision")
    }

    @Test
    fun the_pulse_width_separates_a_body_from_a_phone_by_an_order_of_magnitude() {
        fun widthOf(pulseMillis: Long, peakG: Float): Long {
            val stream = signal(rateHz = 1_000, accelNoiseG = 0f, withBarometer = false) {
                rest(0.5)
                freefall(millis = 300, minG = 0.4f)
                impact(peakG = peakG, pulseMillis = pulseMillis)
            }
            return analyzer.analyse(
                buffer(stream),
                freefallEndNanos(0.5, 300),
                accelSpec,
                1_000f,
            ).pulseWidthNanos
        }

        val human = widthOf(58, 4.2f)
        val rigid = widthOf(3, 25f)

        assertTrue(human > config.scoring.humanPulseNanos, "human pulse ${human / 1e6} ms")
        assertTrue(rigid < config.scoring.rigidPulseNanos, "rigid pulse ${rigid / 1e6} ms")
        assertTrue(human > 8 * rigid, "only ${human / rigid.toDouble()}x apart")
    }

    @Test
    fun vector_6_below_the_rate_floor_the_pulse_width_is_unmeasurable_not_wrong() {
        val stream = signal(rateHz = 50, accelNoiseG = 0f, withBarometer = false) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        val result = analyzer.analyse(
            buffer(stream),
            freefallEndNanos(1.0, 320),
            accelSpec,
            achievedRateHz = 50f,
        )

        assertTrue(result.isFound, "the peak is still found at 50 Hz")
        assertEquals(FeatureVectors.UNMEASURABLE_LONG, result.pulseWidthNanos)
        assertTrue(result.peakG > 2.6f, "the peak itself stays measurable")
    }

    @Test
    fun a_single_sample_pulse_is_unmeasurable_rather_than_infinitely_rigid() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 300, minG = 0.4f)
            impact(peakG = 30f, pulseMillis = 1)
        }
        val result = analyzer.analyse(
            buffer(stream),
            freefallEndNanos(0.5, 300),
            accelSpec,
            achievedRateHz = 200f,
        )

        assertTrue(
            result.pulseWidthNanos == FeatureVectors.UNMEASURABLE_LONG || result.pulseWidthNanos > 0,
            "a pulse width of exactly 0 was reported",
        )
    }

    @Test
    fun vector_12_a_saturating_impact_is_counted_and_does_not_crash() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 452, minG = 0.05f)
            impact(peakG = 40f, pulseMillis = 3, saturateAtG = 16f)
        }
        val result = analyzer.analyse(
            buffer(stream),
            freefallEndNanos(0.5, 452),
            spec = SensorSpec(
                channel = SensorChannel.ACCELEROMETER,
                maxRange = 16f * 9.80665f,
                resolution = 0.0048f,
                maxRateHz = 400f,
            ),
            achievedRateHz = 400f,
        )

        assertTrue(result.saturatedSampleCount > 0, "a 40 g impact produced no clipped samples")
        assertTrue(result.isFound)
    }

    @Test
    fun saturation_is_unmeasurable_when_the_hardware_is_unknown() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 300, minG = 0.4f)
            impact(peakG = 4f, pulseMillis = 50)
        }
        val result =
            analyzer.analyse(buffer(stream), freefallEndNanos(0.5, 300), spec = null, achievedRateHz = 400f)

        assertEquals(FeatureVectors.UNMEASURABLE_INT, result.saturatedSampleCount)
    }

    @Test
    fun a_window_with_no_peak_reports_nothing_found() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) { rest(3.0) }
        val result = analyzer.analyse(
            accel = buffer(stream),
            searchFromNanos = 5_000_000_000L,
            spec = accelSpec,
            achievedRateHz = 200f,
        )

        assertTrue(!result.isFound)
        assertEquals(FeatureVectors.UNMEASURABLE_LONG, result.peakNanos)
        assertTrue(result.peakG.isNaN(), "an empty window reported a peak of ${result.peakG}")
    }

    @Test
    fun ringing_shows_up_as_high_frequency_content_and_a_body_does_not() {
        val rigid = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 452, minG = 0.05f)
            impact(peakG = 25f, pulseMillis = 3, ringingHz = 35.0, ringingAmplitudeG = 3f)
        }
        val body = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }

        val rigidRatio = analyzer.analyse(buffer(rigid), freefallEndNanos(0.5, 452), accelSpec, 400f).highFrequencyRatio
        val bodyRatio = analyzer.analyse(buffer(body), freefallEndNanos(0.5, 320), accelSpec, 400f).highFrequencyRatio

        assertTrue(!rigidRatio.isNaN() && !bodyRatio.isNaN())
        assertTrue(rigidRatio > bodyRatio, "ringing $rigidRatio did not exceed a body's $bodyRatio")
    }

    @Test
    fun the_high_frequency_ratio_is_unmeasurable_below_100_hz() {
        val stream = signal(rateHz = 50, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        val result = analyzer.analyse(buffer(stream), freefallEndNanos(0.5, 320), accelSpec, achievedRateHz = 50f)

        assertTrue(result.highFrequencyRatio.isNaN())
    }

    @Test
    fun the_rebound_count_ignores_the_tail_of_the_main_pulse() {
        val stream = signal(rateHz = 1_000, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            freefall(millis = 300, minG = 0.4f)
            impact(peakG = 20f, pulseMillis = 40, reboundPeaks = 0)
        }
        val result = analyzer.analyse(buffer(stream), freefallEndNanos(0.5, 300), accelSpec, 1_000f)

        assertEquals(0, result.reboundPeakCount)
    }

    @Test
    fun the_impact_delay_is_measured_from_the_end_of_the_free_fall() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        val end = freefallEndNanos(1.0, 320)
        val result = analyzer.analyse(buffer(stream), end, accelSpec, 400f)

        assertTrue(result.delayNanos > 0, "the peak was found before the free fall ended")
        assertTrue(
            result.delayNanos <= config.impactSearchWindowNanos,
            "the peak was found outside the ${config.impactSearchWindowNanos / 1e6} ms search window",
        )
        assertEquals(result.peakNanos - end, result.delayNanos)
    }

    @Test
    fun analysis_is_identical_under_batched_and_live_delivery() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        val accel = stream.filter { it.channel == SensorChannel.ACCELEROMETER }

        val live = RingBuffer3f(accel.size)
        accel.forEach { live.add(it.timestampNanos, it.v0, it.v1, it.v2) }

        val batched = RingBuffer3f(accel.size)
        accel.chunked(400).forEach { batch ->
            batch.forEach { batched.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        }

        val end = freefallEndNanos(1.0, 320)
        assertEquals(
            analyzer.analyse(live, end, accelSpec, 400f),
            analyzer.analyse(batched, end, accelSpec, 400f),
        )
    }
}
