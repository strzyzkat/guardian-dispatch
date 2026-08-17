package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SlumpDetectorTest {
    private val balanced = EngineConfig.forProfile(SensitivityProfile.BALANCED)
    private val frail = EngineConfig.forProfile(SensitivityProfile.FRAIL)

    private fun SlumpDetector.play(samples: List<ImuSample>): List<SlumpEntry> {
        val entries = mutableListOf<SlumpEntry>()
        for (s in samples) {
            if (s.channel != SensorChannel.ACCELEROMETER) continue
            val svmG = MathX.norm(s.v0, s.v1, s.v2) / GRAVITY
            onSample(s.timestampNanos, svmG, s.v0, s.v1, s.v2)?.let { entries += it }
        }
        return entries
    }

    private fun slumpStream(
        degPerS: Float,
        millis: Long,
        rateHz: Int = 200,
        noiseG: Float = 0.004f,
    ) = signal(rateHz = rateHz, withGyroscope = false, withBarometer = false, accelNoiseG = noiseG) {
        rest(seconds = 3.0)
        tilt(degrees = degPerS * millis / 1_000f, overMillis = millis)
        rest(seconds = 1.0)
    }

    @Test
    fun vector_9_seventy_degrees_per_second_for_four_hundred_ms_opens_the_door_on_balanced() {
        val entries = SlumpDetector(balanced).play(slumpStream(degPerS = 70f, millis = 400))

        val entry = entries.firstOrNull()
        assertNotNull(entry, "a 70 deg/s slump did not clear the 60 deg/s BALANCED gate")
        assertTrue(
            entry.tiltRateDegPerS >= balanced.slumpTiltRateDegPerS,
            "reported ${entry.tiltRateDegPerS} deg/s, under the gate it supposedly passed",
        )
    }

    @Test
    fun vector_9_the_same_slump_opens_the_door_on_frail() {
        val entries = SlumpDetector(frail).play(slumpStream(degPerS = 70f, millis = 400))
        assertNotNull(entries.firstOrNull(), "a 70 deg/s slump did not clear the 40 deg/s FRAIL gate")
    }

    @Test
    fun the_gate_is_calibrated_in_real_degrees_per_second() {
        val stream = slumpStream(degPerS = 70f, millis = 2_000)
        assertNotNull(
            SlumpDetector(balanced.copy(slumpTiltRateDegPerS = 66f)).play(stream).firstOrNull(),
            "70 deg/s failed to clear a 66 deg/s gate: the estimate is reading low",
        )
        assertTrue(
            SlumpDetector(balanced.copy(slumpTiltRateDegPerS = 74f)).play(stream).isEmpty(),
            "70 deg/s cleared a 74 deg/s gate: the estimate is reading high",
        )
    }

    @Test
    fun vector_7_a_twenty_five_degree_per_second_tilt_never_opens_the_door() {
        assertTrue(SlumpDetector(balanced).play(slumpStream(degPerS = 25f, millis = 1_000)).isEmpty())
        assertTrue(
            SlumpDetector(frail).play(slumpStream(degPerS = 25f, millis = 1_000)).isEmpty(),
            "25 deg/s cleared the 40 deg/s FRAIL gate",
        )
    }

    @Test
    fun a_brief_flick_delivers_the_angle_but_not_the_duration() {
        val stream = signal(rateHz = 200, withGyroscope = false, withBarometer = false) {
            rest(seconds = 3.0)
            tilt(degrees = 40f, overMillis = 150)
            rest(seconds = 1.0)
        }
        assertTrue(SlumpDetector(balanced).play(stream).isEmpty(), "a 150 ms flick opened the door")
    }

    @Test
    fun rocking_back_and_forth_nets_out_to_nothing() {
        val stream = signal(rateHz = 200, withGyroscope = false, withBarometer = false) {
            rest(seconds = 3.0)
            repeat(25) {
                tilt(degrees = 7f, overMillis = 40)
                tilt(degrees = -7f, overMillis = 40)
            }
            rest(seconds = 1.0)
        }
        assertTrue(SlumpDetector(frail).play(stream).isEmpty(), "rocking opened the door")
    }

    @Test
    fun a_still_phone_never_opens_the_door_at_any_delivery_rate() {
        for (rateHz in listOf(100, 200, 400)) {
            val stream = signal(rateHz = rateHz, withGyroscope = false, withBarometer = false) {
                rest(seconds = 20.0, noiseG = 0.02f)
            }
            assertTrue(
                SlumpDetector(frail).play(stream).isEmpty(),
                "a still phone opened the FRAIL slump door at $rateHz Hz",
            )
        }
    }

    @Test
    fun a_rotation_carried_on_a_large_acceleration_is_out_of_band() {
        val gated = SlumpDetector(frail).play(rotateAtConstantSvm(degPerS = 100f, millis = 600, svmG = 1.4f))
        assertTrue(gated.isEmpty(), "a 0.4 g excursion did not close the band")

        val control = SlumpDetector(frail).play(rotateAtConstantSvm(degPerS = 100f, millis = 600, svmG = 1.0f))
        assertNotNull(control.firstOrNull(), "the control rotation did not open the door either")
    }

    private fun rotateAtConstantSvm(degPerS: Float, millis: Long, svmG: Float): List<ImuSample> {
        val stepNanos = 1_000_000_000L / 200
        val samples = mutableListOf<ImuSample>()
        var t = 0L
        repeat((3_000 + millis).toInt() * 200 / 1_000) { i ->
            val elapsedMillis = i * 1_000L / 200
            val degrees = if (elapsedMillis < 3_000) 0f else degPerS * (elapsedMillis - 3_000) / 1_000f
            val radians = MathX.toRadians(degrees)
            val magnitude = svmG * GRAVITY
            samples += ImuSample(
                t,
                SensorChannel.ACCELEROMETER,
                magnitude * kotlin.math.sin(radians),
                0f,
                magnitude * kotlin.math.cos(radians),
            )
            t += stepNanos
        }
        return samples
    }

    @Test
    fun a_gap_in_the_stream_is_not_evidence_that_the_band_held() {
        val before = signal(rateHz = 200, withGyroscope = false, withBarometer = false) {
            rest(seconds = 3.0)
            tilt(degrees = 14f, overMillis = 200)
        }
        val after = signal(rateHz = 200, withGyroscope = false, withBarometer = false) {
            rest(seconds = 1.0)
        }
        val resumeNanos = before.last().timestampNanos + 2_000_000_000L
        val shifted = after.map { it.copy(timestampNanos = it.timestampNanos + resumeNanos) }

        assertTrue(SlumpDetector(frail).play(before + shifted).isEmpty())
    }

    @Test
    fun a_slump_opens_the_door_once_and_not_once_per_sample() {
        val stream = signal(rateHz = 200, withGyroscope = false, withBarometer = false) {
            rest(seconds = 3.0)
            tilt(degrees = 140f, overMillis = 2_000)
            rest(seconds = 2.0)
        }
        assertEquals(1, SlumpDetector(frail).play(stream).size)
    }

    @Test
    fun the_window_is_the_sustain_duration_wide_at_every_delivery_rate() {
        val slot = frail.slumpMinDurationNanos / 12
        for (rateHz in listOf(100, 200, 400)) {
            val entry = SlumpDetector(frail).play(slumpStream(degPerS = 70f, millis = 400, rateHz = rateHz)).first()
            val spanNanos = entry.triggeredAtNanos - entry.startNanos
            assertTrue(
                spanNanos >= frail.slumpMinDurationNanos && spanNanos <= frail.slumpMinDurationNanos + slot,
                "at $rateHz Hz the window spanned ${spanNanos / 1_000_000} ms, not " +
                    "${frail.slumpMinDurationNanos / 1_000_000} ms +${slot / 1_000_000}",
            )
        }
    }

    @Test
    fun the_door_is_shut_when_the_config_disables_it() {
        val disabled = balanced.copy(slumpEntryEnabled = false)
        assertTrue(SlumpDetector(disabled).play(slumpStream(degPerS = 70f, millis = 400)).isEmpty())
    }

    @Test
    fun reconfiguring_re_reads_the_gate_and_forgets_the_window() {
        val detector = SlumpDetector(balanced.copy(slumpTiltRateDegPerS = 200f))
        assertTrue(detector.play(slumpStream(degPerS = 70f, millis = 400)).isEmpty())

        detector.reconfigure(frail)
        assertNotNull(
            detector.play(slumpStream(degPerS = 70f, millis = 400)).firstOrNull(),
            "the lowered gate was not picked up",
        )
    }

    @Test
    fun a_reset_door_behaves_exactly_like_a_new_one() {
        val first = slumpStream(degPerS = 70f, millis = 400)
        val offset = first.last().timestampNanos + 1_000_000_000L
        val second = first.map { it.copy(timestampNanos = it.timestampNanos + offset) }

        val reused = SlumpDetector(frail)
        assertNotNull(reused.play(first).firstOrNull())
        reused.reset()

        val fresh = SlumpDetector(frail).play(second).single()
        val afterReset = reused.play(second).single()
        assertEquals(fresh, afterReset)
    }

    @Test
    fun the_same_slump_reads_the_same_rate_at_every_delivery_rate() {
        val rates = listOf(100, 200, 400).map { rateHz ->
            SlumpDetector(frail).play(slumpStream(degPerS = 70f, millis = 400, rateHz = rateHz)).first().tiltRateDegPerS
        }
        for (rate in rates) {
            assertEquals(rates.first(), rate, 3f, "rates across tiers: $rates")
        }
    }

    @Test
    fun a_non_finite_sample_neither_opens_the_door_nor_poisons_the_estimate() {
        val detector = SlumpDetector(frail)
        val stream = slumpStream(degPerS = 70f, millis = 400).toMutableList()
        val poisoned = stream[100]
        stream[100] = poisoned.copy(v0 = Float.NaN)
        stream[101] = stream[101].copy(v1 = Float.POSITIVE_INFINITY)

        assertNotNull(detector.play(stream).firstOrNull(), "one bad sample suppressed the whole door")
    }
}
