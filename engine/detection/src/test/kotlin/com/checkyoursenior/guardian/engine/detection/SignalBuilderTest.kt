package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.HPA_PER_METRE
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SignalBuilderTest {
    private fun List<ImuSample>.accel() = filter { it.channel == SensorChannel.ACCELEROMETER }

    private fun List<ImuSample>.minSvmG() = accel().minOf { it.magnitudeG }

    private fun List<ImuSample>.maxSvmG() = accel().maxOf { it.magnitudeG }

    @Test
    fun rest_sits_at_one_g() {
        val stream = signal(rateHz = 100, accelNoiseG = 0f) { rest(seconds = 2.0) }

        assertEquals(200, stream.accel().size)
        assertEquals(1f, stream.minSvmG(), 1e-4f)
        assertEquals(1f, stream.maxSvmG(), 1e-4f)
    }

    @Test
    fun the_same_seed_produces_a_byte_identical_stream() {
        val a = signal(rateHz = 200, seed = 7) {
            rest(1.0)
            gait(2.0)
        }
        val b = signal(rateHz = 200, seed = 7) {
            rest(1.0)
            gait(2.0)
        }
        assertEquals(a, b)
    }

    @Test
    fun a_different_seed_produces_a_different_stream() {
        val a = signal(rateHz = 200, seed = 7) { rest(1.0) }
        val b = signal(rateHz = 200, seed = 8) { rest(1.0) }
        assertTrue(a != b, "the seed had no effect — the noise model is not wired up")
    }

    @Test
    fun freefall_reaches_the_requested_depth() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            rest(1.0)
        }

        assertEquals(0.45f, stream.minSvmG(), 0.02f)
    }

    @Test
    fun freefall_lasts_roughly_the_requested_time_below_the_gate() {
        val rate = 200
        val stream = signal(rateHz = rate, accelNoiseG = 0f) {
            rest(1.0)
            freefall(millis = 320, minG = 0.45f)
            rest(1.0)
        }

        val belowGate = stream.accel().count { it.magnitudeG < 0.62f }
        val millisBelow = belowGate * 1_000.0 / rate

        assertTrue(millisBelow in 80.0..320.0, "$millisBelow ms below the gate")
    }

    @Test
    fun a_deep_drop_reaches_true_weightlessness() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f) {
            rest(0.5)
            freefall(millis = 452, minG = 0.05f)
            rest(0.5)
        }
        assertTrue(stream.minSvmG() < 0.15f, "min ${stream.minSvmG()} g is not a rigid-body drop")
    }

    @Test
    fun impact_reaches_its_peak() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f) {
            rest(0.2)
            impact(peakG = 4.2f, pulseMillis = 58)
        }
        assertEquals(4.2f, stream.maxSvmG(), 0.1f)
    }

    @Test
    fun the_impact_pulse_has_the_requested_full_width_at_half_maximum() {
        val rate = 1_000
        val pulseMillis = 58L
        val stream = signal(rateHz = rate, accelNoiseG = 0f, withBarometer = false) {
            impact(peakG = 5f, pulseMillis = pulseMillis)
        }

        val accel = stream.accel()
        val peak = accel.maxOf { it.magnitudeG }
        val halfMaximum = 1f + (peak - 1f) / 2f
        val above = accel.count { it.magnitudeG >= halfMaximum }
        val measuredMillis = above * 1_000.0 / rate

        assertEquals(pulseMillis.toDouble(), measuredMillis, 6.0)
    }

    @Test
    fun a_rigid_pulse_is_an_order_of_magnitude_narrower_than_a_human_one() {
        val rate = 2_000
        fun widthMillis(pulseMillis: Long): Double {
            val stream = signal(rateHz = rate, accelNoiseG = 0f, withBarometer = false) {
                impact(peakG = 8f, pulseMillis = pulseMillis)
            }
            val accel = stream.accel()
            val half = 1f + (accel.maxOf { it.magnitudeG } - 1f) / 2f
            return accel.count { it.magnitudeG >= half } * 1_000.0 / rate
        }

        val rigid = widthMillis(4)
        val human = widthMillis(60)
        assertTrue(human > 8 * rigid, "human pulse $human ms vs rigid $rigid ms")
    }

    @Test
    fun rebound_peaks_appear_after_the_main_impact() {
        val stream = signal(rateHz = 1_000, accelNoiseG = 0f, withBarometer = false) {
            impact(peakG = 20f, pulseMillis = 4, reboundPeaks = 2)
        }

        val accel = stream.accel()
        val peakIndex = accel.indices.maxBy { accel[it].magnitudeG }
        val peakT = accel[peakIndex].timestampNanos

        val window = accel.filter {
            val dt = it.timestampNanos - peakT
            dt in 50_000_000L..500_000_000L
        }
        val localMaxima = (1 until window.size - 1).count { i ->
            window[i].magnitudeG > 1.5f &&
                window[i].magnitudeG > window[i - 1].magnitudeG &&
                window[i].magnitudeG >= window[i + 1].magnitudeG
        }

        assertEquals(2, localMaxima, "expected exactly the two requested rebound peaks")
    }

    @Test
    fun no_rebound_peaks_are_produced_when_none_are_requested() {
        val stream = signal(rateHz = 1_000, accelNoiseG = 0f, withBarometer = false) {
            impact(peakG = 20f, pulseMillis = 4, reboundPeaks = 0)
        }

        val accel = stream.accel()
        val peakT = accel[accel.indices.maxBy { accel[it].magnitudeG }].timestampNanos
        val window = accel.filter { it.timestampNanos - peakT in 50_000_000L..500_000_000L }

        assertTrue(
            window.none { it.magnitudeG > 1.5f },
            "energy above 1.5 g after a bounce-free impact: ${window.maxOf { it.magnitudeG }}",
        )
    }

    @Test
    fun saturation_clips_at_the_full_scale_range() {
        val stream = signal(rateHz = 400, accelNoiseG = 0f, withBarometer = false) {
            impact(peakG = 40f, pulseMillis = 3)
        }

        assertTrue(stream.maxSvmG() <= SignalBuilder.DEFAULT_FULL_SCALE_G + 0.01f)
        val clipped = stream.accel().count { it.magnitudeG >= SignalBuilder.DEFAULT_FULL_SCALE_G - 0.01f }
        assertTrue(clipped > 0, "a 40 g impact produced no clipped samples")
    }

    @Test
    fun tilt_changes_the_orientation_by_the_requested_angle() {
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(0.5)
            tilt(degrees = 85f, overMillis = 500)
            rest(0.5)
        }

        val accel = stream.accel()
        val first = floatArrayOf(accel.first().v0, accel.first().v1, accel.first().v2)
        val last = floatArrayOf(accel.last().v0, accel.last().v1, accel.last().v2)

        val dot = first[0] * last[0] + first[1] * last[1] + first[2] * last[2]
        val norms = Math.sqrt((first.sumOf { (it * it).toDouble() }) * (last.sumOf { (it * it).toDouble() }))
        val angle = Math.toDegrees(Math.acos((dot / norms).coerceIn(-1.0, 1.0)))

        assertEquals(85.0, angle, 2.0)
    }

    @Test
    fun descending_raises_the_pressure() {
        val stream = signal(rateHz = 200, pressureRateHz = 5) {
            rest(2.0)
            descend(metres = 1.1f, overMillis = 700)
            rest(3.0)
        }

        val pressure = stream.filter { it.channel == SensorChannel.PRESSURE }
        assertTrue(pressure.size > 20, "only ${pressure.size} barometer samples")

        val delta = pressure.last().v0 - pressure.first().v0
        assertTrue(delta > 0f, "descending lowered the pressure — the sign convention is inverted")
        assertEquals(1.1f * HPA_PER_METRE, delta, 0.01f)
    }

    @Test
    fun the_barometer_runs_at_its_own_rate() {
        val stream = signal(rateHz = 200, pressureRateHz = 5) { rest(seconds = 4.0) }
        val pressure = stream.count { it.channel == SensorChannel.PRESSURE }
        assertEquals(20, pressure, "expected 5 Hz over 4 s")
    }

    @Test
    fun channels_can_be_switched_off_for_the_degradation_tests() {
        val stream = signal(rateHz = 100, withGyroscope = false, withBarometer = false) {
            rest(1.0)
        }

        assertTrue(stream.none { it.channel == SensorChannel.GYROSCOPE })
        assertTrue(stream.none { it.channel == SensorChannel.PRESSURE })
        assertTrue(stream.all { it.channel == SensorChannel.ACCELEROMETER })
    }

    @Test
    fun tumble_produces_a_high_and_wandering_angular_rate() {
        val stream = signal(rateHz = 200, withBarometer = false) { tumble(seconds = 0.5) }
        val gyro = stream.filter { it.channel == SensorChannel.GYROSCOPE }

        assertTrue(gyro.maxOf { it.magnitude } > 8f, "tumble peaked below the chaotic band")
    }

    @Test
    fun a_gap_does_not_make_the_barometer_catch_up_in_a_burst() {
        val stream = signal(rateHz = 200, pressureRateHz = 5) {
            rest(1.0)
            gap(millis = 5_000)
            rest(2.0)
        }

        val pressure = stream.filter { it.channel == SensorChannel.PRESSURE }
        val intervals = pressure.zipWithNext { a, b -> b.timestampNanos - a.timestampNanos }
        val nominal = 200_000_000L

        val tooClose = intervals.filter { it < nominal }
        assertTrue(tooClose.isEmpty(), "barometer burst after the gap: $tooClose")
        assertEquals(15, pressure.size, "3 s of live time at 5 Hz")
    }

    @Test
    fun a_gap_advances_time_without_producing_samples() {
        val stream = signal(rateHz = 100, withBarometer = false) {
            rest(0.5)
            gap(millis = 200)
            rest(0.5)
        }

        val accel = stream.accel()
        val gaps = accel.zipWithNext { a, b -> b.timestampNanos - a.timestampNanos }
        assertTrue(gaps.any { it > 150_000_000L }, "no gap in the stream")
        assertEquals(50, accel.count { it.timestampNanos < 500_000_000L }, "0.5 s at 100 Hz")
        assertEquals(100, accel.size, "the gap must not consume samples, only time")
    }

    @Test
    fun jitter_perturbs_timestamps_by_at_most_the_requested_amount() {
        val jitterNanos = 3_000_000L
        val rate = 200
        val stream = signal(rateHz = rate, jitterNanos = jitterNanos, withBarometer = false) {
            rest(1.0)
        }

        val accel = stream.accel()
        val nominalStep = 1_000_000_000L / rate
        val deviations = accel.mapIndexed { i, s -> s.timestampNanos - i * nominalStep }

        assertTrue(deviations.any { it != 0L }, "jitter had no effect")
        assertTrue(
            deviations.all { kotlin.math.abs(it) <= jitterNanos },
            "a timestamp moved by more than the requested jitter: ${deviations.maxOf { kotlin.math.abs(it) }}",
        )
    }

    @Test
    fun still_with_respiration_carries_measurable_low_frequency_energy() {
        val breathing = signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) {
            still(seconds = 12.0, noiseG = 0f, respirationG = 0.01f)
        }
        val dead = signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) {
            still(seconds = 12.0, noiseG = 0f, respirationG = 0f)
        }

        val breathingSpread = breathing.maxSvmG() - breathing.minSvmG()
        val deadSpread = dead.maxSvmG() - dead.minSvmG()

        assertTrue(breathingSpread > 0.015f, "respiration amplitude $breathingSpread")
        assertTrue(deadSpread < 1e-4f, "a dead-still phone moved by $deadSpread g")
    }

    @Test
    fun timestamps_are_non_decreasing_across_every_segment_type() {
        val stream = signal(rateHz = 200) {
            rest(1.0)
            gait(2.0)
            freefall(320, 0.45f)
            impact(4.2f, 58)
            tilt(85f)
            descend(1.1f)
            still(5.0, respirationG = 0.01f)
        }

        val byChannel = stream.groupBy { it.channel }
        byChannel.forEach { (channel, list) ->
            list.zipWithNext { a, b ->
                assertTrue(
                    b.timestampNanos >= a.timestampNanos,
                    "$channel went backwards: ${a.timestampNanos} -> ${b.timestampNanos}",
                )
            }
        }
    }

    @Test
    fun a_full_fall_scenario_carries_every_feature_the_detector_needs() {
        val stream = signal(rateHz = 200) {
            rest(2.0)
            gait(seconds = 6.0, cadenceHz = 1.8)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58)
            tilt(degrees = 85f)
            descend(metres = 1.1f)
            still(seconds = 16.0, respirationG = 0.008f)
        }

        assertTrue(stream.minSvmG() < 0.62f, "no free-fall episode")
        assertTrue(stream.maxSvmG() > 2.6f, "impact below the BALANCED gate")
        assertTrue(stream.any { it.channel == SensorChannel.PRESSURE })
        assertTrue(stream.any { it.channel == SensorChannel.GYROSCOPE })
        assertTrue(stream.accel().first().magnitude in (GRAVITY * 0.9f)..(GRAVITY * 1.1f))
    }
}
