package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.engine.detection.signal
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImmobilityWatcherTest {
    private val second = 1_000_000_000L
    private val config = EngineConfig()

    private fun accelBuffer(samples: List<ImuSample>): RingBuffer3f =
        channelBuffer(samples, SensorChannel.ACCELEROMETER)

    private fun gyroBuffer(samples: List<ImuSample>): RingBuffer3f =
        channelBuffer(samples, SensorChannel.GYROSCOPE)

    private fun channelBuffer(samples: List<ImuSample>, channel: SensorChannel): RingBuffer3f {
        val ofChannel = samples.filter { it.channel == channel }
        val buf = RingBuffer3f(capacity = maxOf(ofChannel.size, 1))
        ofChannel.forEach { buf.add(it.timestampNanos, it.v0, it.v1, it.v2) }
        return buf
    }

    private fun runToTermination(
        watcher: ImmobilityWatcher,
        accel: RingBuffer3f,
        gyro: RingBuffer3f?,
        startNanos: Long = 0L,
        windowNanos: Long = config.immobilityWindowNanos,
    ): Pair<ImmobilityAnalysis, Long> {
        watcher.begin(startNanos)
        var now = startNanos
        val limit = startNanos + windowNanos + second
        while (now <= limit) {
            val analysis = watcher.evaluate(accel, gyro, now)
            if (analysis.outcome != ImmobilityOutcome.WATCHING) return analysis to now
            now += config.immobilityEvaluationPeriodNanos
        }
        error("watcher never terminated within ${(limit - startNanos) / second} s")
    }

    @Test
    fun a_person_lying_still_and_breathing_completes_the_window() {
        val stream = signal(withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.01f, respirationHz = 0.28)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, at) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.COMPLETE, analysis.outcome, "read as $analysis")
        assertEquals(1.0f, analysis.immobilityRatio, 0.001f)
        assertTrue(analysis.postImpactActivityG < 0.02f, "activity was ${analysis.postImpactActivityG} g")
        assertEquals(config.immobilityWindowNanos, at, "completed at $at, not at the window end")
    }

    @Test
    fun a_breathing_body_shows_respiration_band_energy_and_a_phone_on_tiles_does_not() {
        val body = signal(withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.01f, respirationHz = 0.28)
        }
        val phone = signal(withBarometer = false, seed = 7) {
            still(seconds = 16.0, respirationG = 0f)
        }
        val scoring = config.scoring

        val (bodyAnalysis, _) = runToTermination(ImmobilityWatcher(config), accelBuffer(body), gyroBuffer(body))
        val (phoneAnalysis, _) = runToTermination(ImmobilityWatcher(config), accelBuffer(phone), gyroBuffer(phone))

        assertTrue(
            bodyAnalysis.respirationBandEnergy > scoring.rampRespirationHi,
            "a breathing body read ${bodyAnalysis.respirationBandEnergy}, " +
                "below the top of the fall ramp (${scoring.rampRespirationHi})",
        )
        assertTrue(
            phoneAnalysis.respirationBandEnergy < scoring.rampRespirationLo,
            "a phone on tiles read ${phoneAnalysis.respirationBandEnergy}, " +
                "above the bottom of the fall ramp (${scoring.rampRespirationLo})",
        )
    }

    @Test
    fun the_respiration_noise_floor_clears_the_scorer_ramp_at_every_rate_the_engine_arms_at() {
        val scoring = config.scoring

        for (rateHz in listOf(100, 200)) {
            for (seed in 1L..10L) {
                val phone = signal(rateHz = rateHz, withBarometer = false, seed = seed) {
                    still(seconds = 16.0, respirationG = 0f)
                }
                val (analysis, _) = runToTermination(ImmobilityWatcher(config), accelBuffer(phone), gyroBuffer(phone))

                assertTrue(
                    analysis.respirationBandEnergy < scoring.rampNoRespirationLo,
                    "$rateHz Hz seed $seed read ${analysis.respirationBandEnergy}, above rampNoRespirationLo " +
                        "(${scoring.rampNoRespirationLo}) - a phone on tiles would look like it was breathing",
                )
            }
        }
    }

    @Test
    fun at_50hz_the_noise_floor_crosses_the_ramp_but_the_resulting_bias_stays_bounded() {
        val scoring = config.scoring

        for (seed in 1L..10L) {
            val phone = signal(rateHz = 50, withBarometer = false, seed = seed) {
                still(seconds = 16.0, respirationG = 0f)
            }
            val (analysis, _) = runToTermination(ImmobilityWatcher(config), accelBuffer(phone), gyroBuffer(phone))

            assertTrue(
                analysis.respirationBandEnergy < scoring.rampRespirationLo,
                "seed $seed read ${analysis.respirationBandEnergy}, at or above rampRespirationLo " +
                    "(${scoring.rampRespirationLo}) - sensor noise would be scoring as a person breathing",
            )
        }
    }

    @Test
    fun shallow_breathing_still_clears_the_top_of_the_fall_ramp() {
        val stream = signal(withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.004f, respirationHz = 0.3)
        }

        val (analysis, _) = runToTermination(ImmobilityWatcher(config), accelBuffer(stream), gyroBuffer(stream))

        assertTrue(
            analysis.respirationBandEnergy > config.scoring.rampRespirationHi,
            "shallow breathing read ${analysis.respirationBandEnergy}, " +
                "below the top of the fall ramp (${config.scoring.rampRespirationHi})",
        )
    }

    @Test
    fun movement_partway_through_the_window_rejects_as_recovered_movement() {
        val stream = signal(withBarometer = false) {
            still(seconds = 8.0, respirationG = 0.01f)
            move(seconds = 8.0)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, at) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.RECOVERED_MOVEMENT, analysis.outcome, "read as $analysis")
        assertTrue(
            at < 12 * second,
            "the rejection nearly waited for the full window: fired at ${at / 1e9} s",
        )
        assertTrue(
            analysis.immobilityRatio < config.immobilityRequiredRatio,
            "ratio ${analysis.immobilityRatio} would have passed the G5 gate",
        )
    }

    @Test
    fun the_early_exit_fires_as_soon_as_the_ratio_becomes_unreachable_not_at_the_window_end() {
        val stream = signal(withBarometer = false) {
            move(seconds = 16.0)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, at) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.RECOVERED_MOVEMENT, analysis.outcome, "read as $analysis")
        assertTrue(at < 5 * second, "took ${at / 1e9} s to give up on a user who never stopped moving")
    }

    @Test
    fun a_brief_twitch_well_inside_the_allowance_does_not_reject() {
        val stream = signal(withBarometer = false) {
            still(seconds = 5.0, respirationG = 0.01f)
            move(seconds = 1.0)
            still(seconds = 10.0, respirationG = 0.01f)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, _) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.COMPLETE, analysis.outcome, "read as $analysis")
        assertTrue(
            analysis.immobilityRatio >= config.immobilityRequiredRatio,
            "ratio ${analysis.immobilityRatio} below the required ${config.immobilityRequiredRatio}",
        )
    }

    @Test
    fun rotation_alone_breaks_stillness_even_though_the_acceleration_never_leaves_the_band() {
        val stream = signal(withBarometer = false) {
            still(seconds = 2.0, respirationG = 0.01f)
            tilt(degrees = 60f, overMillis = 4_000)
            still(seconds = 10.0, respirationG = 0.01f)
        }
        val accel = accelBuffer(stream)

        val withGyro = runToTermination(ImmobilityWatcher(config), accel, gyroBuffer(stream)).first
        val withoutGyro = runToTermination(ImmobilityWatcher(config), accel, gyro = null).first

        assertEquals(
            ImmobilityOutcome.COMPLETE,
            withoutGyro.outcome,
            "the test is not testing anything: acceleration alone already rejected this ($withoutGyro)",
        )
        assertEquals(ImmobilityOutcome.RECOVERED_MOVEMENT, withGyro.outcome, "read as $withGyro")
    }

    @Test
    fun a_device_with_no_gyroscope_is_judged_on_acceleration_alone() {
        val stream = signal(withBarometer = false, withGyroscope = false) {
            still(seconds = 16.0, respirationG = 0.01f)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, _) = runToTermination(watcher, accelBuffer(stream), gyro = null)

        assertEquals(ImmobilityOutcome.COMPLETE, analysis.outcome, "read as $analysis")
        assertEquals(1.0f, analysis.immobilityRatio, 0.001f)
    }

    @Test
    fun a_window_with_no_samples_reports_an_unmeasurable_ratio_never_a_still_one() {
        val stream = signal(withBarometer = false) {
            still(seconds = 1.0)
            gap(millis = 20_000)
            still(seconds = 1.0)
        }
        val watcher = ImmobilityWatcher(config)
        watcher.begin(startNanos = 2 * second)

        val analysis = watcher.evaluate(accelBuffer(stream), gyroBuffer(stream), nowNanos = 22 * second)

        assertTrue(analysis.immobilityRatio.isNaN(), "ratio was ${analysis.immobilityRatio}")
        assertTrue(analysis.postImpactActivityG.isNaN(), "activity was ${analysis.postImpactActivityG}")
        assertTrue(
            analysis.outcome != ImmobilityOutcome.RECOVERED_MOVEMENT,
            "an absence of data was read as the user getting up",
        )
    }

    @Test
    fun respiration_is_unmeasurable_when_the_analysed_span_is_shorter_than_eight_seconds() {
        val stream = signal(withBarometer = false) {
            still(seconds = 3.0, respirationG = 0.01f)
            move(seconds = 13.0)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, at) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.RECOVERED_MOVEMENT, analysis.outcome, "read as $analysis")
        assertTrue(at < 8 * second, "the window ran for ${at / 1e9} s, so the 8 s floor was not exercised")
        assertTrue(
            analysis.respirationBandEnergy.isNaN(),
            "${at / 1e9} s of data produced a respiration reading of ${analysis.respirationBandEnergy}",
        )
    }

    @Test
    fun respiration_is_unmeasurable_below_the_achieved_rate_floor() {
        val stream = signal(rateHz = 20, withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.01f)
        }
        val watcher = ImmobilityWatcher(config)

        val (analysis, _) = runToTermination(watcher, accelBuffer(stream), gyroBuffer(stream))

        assertEquals(ImmobilityOutcome.COMPLETE, analysis.outcome, "read as $analysis")
        assertTrue(
            analysis.respirationBandEnergy.isNaN(),
            "a 20 Hz stream produced a respiration reading of ${analysis.respirationBandEnergy}",
        )
    }

    @Test
    fun batched_delivery_reaches_the_same_numbers_as_live_delivery() {
        val stream = signal(withBarometer = false) {
            still(seconds = 8.0, respirationG = 0.01f)
            move(seconds = 0.6)
            still(seconds = 8.0, respirationG = 0.01f)
        }
        val accel = accelBuffer(stream)

        val live = runToTermination(ImmobilityWatcher(config), accel, gyroBuffer(stream)).first
        val watcher = ImmobilityWatcher(config)
        watcher.begin(0L)
        var batched = watcher.evaluate(accel, gyroBuffer(stream), 0L)
        var now = 0L
        while (batched.outcome == ImmobilityOutcome.WATCHING && now <= 16 * second) {
            now += second
            batched = watcher.evaluate(accel, gyroBuffer(stream), now)
        }

        assertEquals(live.outcome, batched.outcome, "live $live vs batched $batched")
        assertEquals(live.immobilityRatio, batched.immobilityRatio, 0.001f)
        assertEquals(live.postImpactActivityG, batched.postImpactActivityG, 0.001f)
    }

    @Test
    fun the_ratio_does_not_depend_on_the_sample_rate() {
        val at100 = runToTermination(
            ImmobilityWatcher(config),
            accelBuffer(signal(rateHz = 100, withBarometer = false) { still(seconds = 16.0, respirationG = 0.01f) }),
            gyro = null,
        ).first
        val at200 = runToTermination(
            ImmobilityWatcher(config),
            accelBuffer(signal(rateHz = 200, withBarometer = false) { still(seconds = 16.0, respirationG = 0.01f) }),
            gyro = null,
        ).first

        assertEquals(at100.outcome, at200.outcome)
        assertEquals(at100.immobilityRatio, at200.immobilityRatio, 0.005f)
        assertTrue(
            abs(at100.respirationBandEnergy - at200.respirationBandEnergy) < 0.05f,
            "respiration read ${at100.respirationBandEnergy} at 100 Hz and " +
                "${at200.respirationBandEnergy} at 200 Hz",
        )
    }

    @Test
    fun the_frail_profile_completes_after_its_shorter_twelve_second_window() {
        val frail = EngineConfig.forProfile(SensitivityProfile.FRAIL)
        val stream = signal(withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.01f)
        }
        val watcher = ImmobilityWatcher(frail)

        val (analysis, at) = runToTermination(
            watcher,
            accelBuffer(stream),
            gyroBuffer(stream),
            windowNanos = frail.immobilityWindowNanos,
        )

        assertEquals(ImmobilityOutcome.COMPLETE, analysis.outcome, "read as $analysis")
        assertEquals(12 * second, at, "completed at ${at / 1e9} s, not at the 12 s FRAIL window end")
    }

    @Test
    fun reconfigure_between_incidents_takes_the_new_window_length() {
        val frail = EngineConfig.forProfile(SensitivityProfile.FRAIL)
        val stream = signal(withBarometer = false) {
            still(seconds = 16.0, respirationG = 0.01f)
        }
        val watcher = ImmobilityWatcher(config)
        watcher.reconfigure(frail)

        val (_, at) = runToTermination(
            watcher,
            accelBuffer(stream),
            gyroBuffer(stream),
            windowNanos = frail.immobilityWindowNanos,
        )

        assertEquals(12 * second, at)
    }

    @Test
    fun post_impact_activity_is_the_mean_absolute_deviation_from_one_g() {
        val stream = signal(withBarometer = false, accelNoiseG = 0f) {
            move(seconds = 16.0)
        }
        val watcher = ImmobilityWatcher(config)
        watcher.begin(0L)

        val analysis = watcher.evaluate(accelBuffer(stream), gyro = null, nowNanos = config.immobilityWindowNanos)

        assertEquals(0.382f, analysis.postImpactActivityG, 0.02f)
    }
}
