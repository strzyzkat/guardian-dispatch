package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FallDetectionEngineImplTest : EngineTestSupport() {
    @Test
    fun an_engine_that_was_never_started_is_idle_and_says_nothing() {
        val engine = engine()

        engine.onSample(ImuSample(0L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f))
        engine.onTick(1_000_000_000L)

        assertEquals(EngineState.IDLE, engine.state)
        assertTrue(events.isEmpty(), "an unstarted engine emitted $events")
    }

    @Test
    fun start_enters_monitoring_and_asks_for_the_vigilant_tier() {
        val engine = started()

        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(listOf(EngineState.MONITORING), visitedStates)
        assertEquals(listOf(SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun a_device_with_no_accelerometer_is_broken_and_never_claims_to_be_monitoring() {
        val engine = engine()

        val gyroOnly = listOf(SensorSpec(SensorChannel.GYROSCOPE, 34.9f, 0.001f, 200f))
        engine.start(DeviceSensorProfile("no-accel", gyroOnly), sink)

        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(1, degradations.size)
        assertTrue(degradations.single().fatal, "a missing accelerometer must be fatal")
        assertTrue(visitedStates.isEmpty())
    }

    @Test
    fun a_device_with_no_barometer_or_gyroscope_is_degraded_but_still_monitors() {
        val engine = engine()

        engine.start(
            DeviceSensorProfile("accel-only", listOf(SensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 200f))),
            sink,
        )

        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(2, degradations.size, "expected one for the gyro and one for the barometer")
        assertTrue(degradations.none { it.fatal })
    }

    @Test
    fun stop_returns_to_idle_and_delivers_no_further_events() {
        val engine = started()

        engine.stop()
        val afterStop = events.size
        engine.play(humanFall(stillSeconds = 2.0))

        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(afterStop, events.size, "events arrived after stop(): ${events.drop(afterStop)}")
    }

    @Test
    fun ten_seconds_of_rest_produce_no_candidate_at_all() {
        val engine = started()

        engine.play(signal(rateHz = 100, accelNoiseG = 0.01f) { rest(seconds = 10.0) })

        assertEquals(EngineState.MONITORING, engine.state)
        assertTrue(rejections.isEmpty(), "rest produced ${rejections.map { it.verdict.suppressionReason }}")
        assertTrue(falls.isEmpty())
        assertEquals(listOf(SamplingTier.VIGILANT), tiers, "rest must never escalate")
    }

    @Test
    fun a_freefall_trip_escalates_to_armed_immediately() {
        val engine = started()
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 2.0)
            freefall(millis = 320, minG = 0.45f)
        }.filter { it.timestampNanos <= 2_150_000_000L }

        engine.play(stream)

        assertEquals(EngineState.FREEFALL_CANDIDATE, engine.state)
        assertEquals(listOf(SamplingTier.VIGILANT, SamplingTier.ARMED), tiers)
        assertTrue(visitedStates.contains(EngineState.FREEFALL_CANDIDATE))
    }

    @Test
    fun a_freefall_shorter_than_the_minimum_is_rejected_and_the_tier_drops_back() {
        val engine = started()
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 2.0)
            freefall(millis = 40, minG = 0.4f)
            impact(peakG = 3.5f, pulseMillis = 20, tailMillis = 100)
            still(seconds = 2.0)
        }

        engine.play(stream)

        assertEquals(SuppressionReason.FREEFALL_TOO_SHORT, soleReason)
        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(listOf(SamplingTier.VIGILANT, SamplingTier.ARMED, SamplingTier.VIGILANT), tiers)
    }

    @Test
    fun a_freefall_longer_than_the_maximum_is_rejected_as_too_long() {
        val engine = started()
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 2.0)
            freefall(millis = 1_400, minG = 0.3f)
            still(seconds = 2.0)
        }

        engine.play(stream)

        assertEquals(SuppressionReason.FREEFALL_TOO_LONG, soleReason)
        assertEquals(EngineState.MONITORING, engine.state)
    }

    @Test
    fun a_freefall_with_no_impact_at_all_is_rejected_as_no_impact_in_window() {
        val engine = started()
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 2.0)
            freefall(millis = 320, minG = 0.45f)
            rest(seconds = 3.0)
        }

        engine.play(stream)

        assertEquals(SuppressionReason.NO_IMPACT_IN_WINDOW, soleReason)
        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(-1L, rejections.single().verdict.impactTimestampNanos)
    }

    @Test
    fun a_peak_below_the_profile_minimum_is_rejected_as_impact_too_weak() {
        val engine = started()
        val stream = signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 2.0)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 1.9f, pulseMillis = 80, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 300)
            still(seconds = 3.0)
        }

        engine.play(stream)

        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, soleReason)
        assertEquals(1.9f, rejections.single().verdict.features.impactPeakG, 0.15f)
    }

    @Test
    fun the_same_weak_impact_is_a_fall_on_the_frail_profile() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))
        val stream = signal(rateHz = 200, accelNoiseG = 0.004f) {
            rest(seconds = 3.0)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.12f)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 1.95f, pulseMillis = 80, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            descend(metres = 1.1f, overMillis = 700)
            still(seconds = 18.0, respirationG = 0.01f)
        }

        engine.play(stream)

        assertEquals(1, falls.size, "FRAIL rejected a 1.95 g fall: ${rejections.map { it.verdict.explanation }}")
        assertEquals(EngineState.FALL_CONFIRMED, engine.state)
    }

    @Test
    fun a_human_fall_runs_the_whole_machine_and_is_confirmed() {
        val engine = started()

        engine.play(humanFall())

        assertEquals(1, falls.size, "no fall detected; rejections: ${rejections.map { it.verdict.explanation }}")
        assertEquals(EngineState.FALL_CONFIRMED, engine.state)
        assertEquals(
            listOf(
                EngineState.MONITORING,
                EngineState.FREEFALL_CANDIDATE,
                EngineState.IMPACT_ANALYSIS,
                EngineState.IMMOBILITY_WATCH,
                EngineState.FALL_CONFIRMED,
            ),
            visitedStates,
        )

        val verdict = falls.single().verdict
        assertTrue(verdict.isFall)
        assertNull(verdict.suppressionReason)
        assertTrue(verdict.impactTimestampNanos > 0)
        assertTrue(verdict.explanation.startsWith("FALL"), verdict.explanation)
    }

    @Test
    fun `a confirmed fall carries a fully populated feature vector`() {
        val engine = started()

        engine.play(humanFall())

        val f = falls.single().verdict.features
        assertEquals(0.45f, f.freefallMinG, 0.08f)
        assertTrue(
            f.freefallDurationNanos in EngineConfig().freefallMinDurationNanos..320_000_000L,
            "freefall duration ${f.freefallDurationNanos / 1_000_000} ms",
        )
        assertEquals(4.2f, f.impactPeakG, 0.3f)
        assertNear(58_000_000L, f.impactPulseWidthNanos, 20_000_000L, "pulse width")
        assertTrue(f.saturatedSampleCount >= 0, "saturation was not measured on a ±16 g profile")
        assertEquals(85f, f.postureChangeDeg, 10f)
        assertTrue(f.totalRotationDeg > 60f, "rotation read ${f.totalRotationDeg} deg")
        assertTrue(f.altitudeDropM > 0.5f, "altitude read ${f.altitudeDropM} m")
        assertTrue(f.preFallGaitDetected, "the 6 s of walking before the fall went unseen")
        assertTrue(f.immobilityRatio > 0.9f, "immobility read ${f.immobilityRatio}")
        assertTrue(f.respirationBandEnergy > 0.1f, "respiration read ${f.respirationBandEnergy}")
        assertTrue(f.fallConfidence >= EngineConfig().fallConfidenceThreshold, "conf ${f.fallConfidence}")
        assertTrue(f.dropConfidence < EngineConfig().dropVetoThreshold, "drop ${f.dropConfidence}")
    }

    @Test
    fun a_dropped_phone_clears_every_gate_and_is_stopped_by_the_veto() {
        val engine = started(profile = fastDevice)

        engine.play(deviceDrop())

        assertEquals(
            SuppressionReason.CLASSIFIED_AS_DEVICE_DROP,
            soleReason,
            rejections.single().verdict.explanation,
        )
        assertTrue(falls.isEmpty())
        assertEquals(EngineState.MONITORING, engine.state)
        val f = rejections.single().verdict.features
        assertTrue(f.dropConfidence >= EngineConfig().dropVetoThreshold, "drop ${f.dropConfidence}")
    }

    @Test
    fun at_two_hundred_hertz_the_same_drop_is_stopped_by_confidence_not_by_the_veto() {
        val engine = started()

        engine.play(deviceDrop(rateHz = 200))

        assertTrue(falls.isEmpty(), "a 200 Hz drop alarmed")
        assertEquals(SuppressionReason.LOW_CONFIDENCE, rejections.first().verdict.suppressionReason)
        assertTrue(
            rejections.first().verdict.features.dropConfidence < EngineConfig().dropVetoThreshold,
            "the veto fired after all at 200 Hz: ${rejections.first().verdict.explanation}",
        )
    }

    @Test
    fun a_user_who_gets_up_during_the_watch_is_recovered_movement() {
        val engine = started()

        engine.play(humanFall(stillSeconds = 10.0, moveAtSeconds = 8.0))

        assertEquals(SuppressionReason.RECOVERED_MOVEMENT, rejections.first().verdict.suppressionReason)
        assertTrue(falls.isEmpty())
        assertEquals(EngineState.MONITORING, engine.state)
        assertTrue(visitedStates.contains(EngineState.IMMOBILITY_WATCH))
    }

    @Test
    fun an_unreliable_sensor_during_the_episode_suppresses_the_candidate() {
        val engine = started()
        val stream = humanFall(stillSeconds = 18.0).map { sample ->
            if (sample.timestampNanos in 9_400_000_000L..9_500_000_000L) {
                sample.copy(accuracy = SensorAccuracy.UNRELIABLE)
            } else {
                sample
            }
        }

        engine.play(stream)

        assertEquals(SuppressionReason.SENSOR_UNRELIABLE, soleReason)
    }

    @Test
    fun notify_cancelled_cools_down_and_returns_to_monitoring_when_the_cooldown_expires() {
        val config = EngineConfig()
        val engine = started(config)
        engine.play(humanFall())
        val atCancel = clock.nowNanos()

        engine.notifyCancelled(atCancel)
        assertEquals(EngineState.COOLDOWN, engine.state)

        clock.advanceTo(atCancel + config.cooldownNanos)

        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(SamplingTier.VIGILANT, tiers.last())
    }

    @Test
    fun a_candidate_during_the_cooldown_is_muted_and_does_not_burn_power_on_armed() {
        val engine = started()
        engine.play(humanFall())
        engine.notifyCancelled(clock.nowNanos())
        val tiersBefore = tiers.size
        val base = clock.nowNanos()

        engine.play(
            signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
                rest(seconds = 1.0)
                freefall(millis = 320, minG = 0.45f)
                impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
                still(seconds = 2.0)
            }.map { it.copy(timestampNanos = it.timestampNanos + base) },
        )

        assertEquals(SuppressionReason.ENGINE_MUTED, rejections.last().verdict.suppressionReason)
        assertEquals(EngineState.COOLDOWN, engine.state)
        assertEquals(tiersBefore, tiers.size, "the muted engine still escalated: ${tiers.drop(tiersBefore)}")
    }

    @Test
    fun the_armed_hold_expires_back_to_vigilant_without_waiting_for_the_watch() {
        val engine = started()

        engine.play(humanFall())

        val armedAt = eventsOf<EngineEvent.TierRequested>().first { it.tier == SamplingTier.ARMED }.atNanos
        val backToVigilant = eventsOf<EngineEvent.TierRequested>()
            .firstOrNull { it.tier == SamplingTier.VIGILANT && it.atNanos > armedAt }
        assertNotNull(backToVigilant, "ARMED was never released; tiers=$tiers")
        assertTrue(
            backToVigilant.atNanos - armedAt <= FallDetectionEngineImpl.ARMED_HOLD_NANOS,
            "ARMED was held for ${(backToVigilant.atNanos - armedAt) / 1_000_000} ms",
        )
    }

    @Test
    fun a_restart_leaves_the_new_run_no_timer_from_the_candidate_it_abandoned() {
        val engine = started()
        engine.play(
            signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
                rest(seconds = 2.0)
                freefall(millis = 320, minG = 0.45f)
            }.filter { it.timestampNanos <= 2_150_000_000L },
        )
        assertEquals(EngineState.FREEFALL_CANDIDATE, engine.state)

        engine.start(DeviceSensorProfile.CONSERVATIVE_DEFAULT, sink)
        val eventsAtRestart = events.size

        assertEquals(
            0,
            scheduler.pendingCount,
            "the restarted engine still owes the scheduler ${scheduler.pendingCount} task(s) " +
                "from the candidate it abandoned",
        )
        clock.advanceBy(FallDetectionEngineImpl.ARMED_HOLD_NANOS * 2)
        assertEquals(
            emptyList(),
            events.drop(eventsAtRestart),
            "the previous candidate's timer fired into the restarted run",
        )
    }

    @Test
    fun a_reconfigure_mid_candidate_does_not_leave_the_escalation_watch_armed() {
        val engine = started()
        engine.play(
            signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) {
                rest(seconds = 2.0)
                freefall(millis = 320, minG = 0.45f)
            }.filter { it.timestampNanos <= 2_150_000_000L },
        )
        assertEquals(EngineState.FREEFALL_CANDIDATE, engine.state)

        engine.reconfigure(EngineConfig())
        val degradationsAtReconfigure = degradations.size
        val base = clock.nowNanos()

        engine.play(
            signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
                rest(seconds = 1.0)
            }.map { it.copy(timestampNanos = it.timestampNanos + base) },
        )

        assertEquals(
            degradationsAtReconfigure,
            degradations.size,
            "the reconfigured engine reported ${degradations.drop(degradationsAtReconfigure).map { it.reason }} " +
                "for a candidate it had already abandoned",
        )
    }

    @Test
    fun a_step_detector_fills_in_the_pre_fall_step_count() {
        val withSteps = DeviceSensorProfile(
            id = "with-pedometer",
            sensors = DeviceSensorProfile.CONSERVATIVE_DEFAULT.sensors +
                SensorSpec(SensorChannel.STEP_DETECTOR, 1f, 1f, 10f),
        )
        val engine = started(profile = withSteps)
        val walk = humanFall().flatMap { sample ->
            if (sample.channel == SensorChannel.ACCELEROMETER && sample.timestampNanos % 500_000_000L < 5_000_000L) {
                listOf(sample, ImuSample(sample.timestampNanos, SensorChannel.STEP_DETECTOR, 1f))
            } else {
                listOf(sample)
            }
        }

        engine.play(walk)

        val steps = falls.single().verdict.features.preFallStepCount
        assertTrue(steps > 10, "counted only $steps steps in the 30 s before the fall")
    }

    @Test
    fun a_device_with_no_step_detector_reports_minus_one_steps_not_zero() {
        val engine = started()

        engine.play(humanFall())

        assertEquals(-1, falls.single().verdict.features.preFallStepCount)
    }

    @Test
    fun samples_carrying_nan_are_dropped_and_counted_rather_than_poisoning_the_buffer() {
        val config = EngineConfig(heartbeatPeriodNanos = 1_000_000_000L)
        val engine = started(config)
        val poisoned = signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) {
            rest(seconds = 4.0)
        }.map { sample ->
            if (sample.timestampNanos in 1_000_000_000L..1_100_000_000L) sample.copy(v0 = Float.NaN) else sample
        }

        engine.play(poisoned)

        val beat = eventsOf<EngineEvent.Heartbeat>().last()
        assertTrue(beat.droppedSamples > 0, "no dropped samples were counted")
        assertEquals(EngineState.MONITORING, engine.state)
        assertTrue(falls.isEmpty())
    }

    @Test
    fun an_escalation_that_arrives_late_is_degraded_with_the_latency_it_measured() {
        val engine = started()
        val slowStep = 20_000_000L
        val fastStep = 2_500_000L
        val samples = mutableListOf<ImuSample>()
        var t = 0L
        fun emit(svmG: Float, step: Long) {
            samples += ImuSample(t, SensorChannel.ACCELEROMETER, 0f, 0f, svmG * GRAVITY)
            t += step
        }
        repeat(100) { emit(1f, slowStep) }
        repeat(10) { emit(0.4f, slowStep) }
        repeat(80) { emit(0.4f, fastStep) }
        repeat(200) { emit(1f, fastStep) }

        engine.play(samples)

        val late = degradations.single { it.reason.contains("escalation to ARMED took") }
        assertFalse(late.fatal, "a late escalation is Degraded, not Broken")
        val measuredMillis = Regex("took (\\d+) ms").find(late.reason)?.groupValues?.get(1)?.toInt()
        assertNotNull(measuredMillis, late.reason)
        assertTrue(measuredMillis in 195..215, "measured $measuredMillis ms for a 200 ms escalation")
    }

    @Test
    fun reconfigure_resizes_the_ring_buffer_when_the_window_length_changes() {
        val engine = started()
        engine.play(signal(rateHz = 100, accelNoiseG = 0f) { rest(seconds = 3.0) })

        engine.reconfigure(EngineConfig(ringBufferSeconds = 60))
        engine.play(
            signal(rateHz = 100, accelNoiseG = 0f) { rest(seconds = 3.0) }
                .map { it.copy(timestampNanos = it.timestampNanos + 3_000_000_000L) },
        )

        val snapshot = engine.snapshotRingBuffer(4_500_000_000L, 1_000_000_000L, 1_000_000_000L)
        assertTrue(snapshot.isNotEmpty())
        assertTrue(snapshot.none { it.timestampNanos < 3_000_000_000L }, "pre-reconfigure samples survived")
    }

    @Test
    fun heartbeats_arrive_at_the_configured_period_and_count_what_was_processed() {
        val config = EngineConfig(heartbeatPeriodNanos = 1_000_000_000L)
        val engine = started(config)

        engine.play(signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) { rest(seconds = 5.0) })

        val beats = eventsOf<EngineEvent.Heartbeat>()
        assertEquals(5, beats.size, "expected one heartbeat per second of a 5 s stream")
        assertTrue(beats.all { it.state == EngineState.MONITORING })
        assertTrue(beats.last().samplesProcessed >= 490, "counted only ${beats.last().samplesProcessed} samples")
    }

    @Test
    fun `a stream that stops is reported broken once`() {
        val config = EngineConfig()
        val engine = started(config)
        engine.play(signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) { rest(seconds = 2.0) })
        val quietAt = clock.nowNanos()

        engine.onTick(quietAt + config.streamStaleNanos + 1)
        engine.onTick(quietAt + config.streamStaleNanos * 2)

        val stale = degradations.filter { it.fatal }
        assertEquals(1, stale.size, "expected exactly one stale-stream report, got ${degradations.map { it.reason }}")
    }

    @Test
    fun samples_resuming_after_a_stall_re_arm_the_watchdog() {
        val config = EngineConfig()
        val engine = started(config)
        engine.play(signal(rateHz = 100, accelNoiseG = 0f, withBarometer = false) { rest(seconds = 2.0) })
        val quietAt = clock.nowNanos()
        engine.onTick(quietAt + config.streamStaleNanos + 1)

        clock.advanceTo(quietAt + config.streamStaleNanos + 2)
        engine.onSample(ImuSample(clock.nowNanos(), SensorChannel.ACCELEROMETER, 0f, 0f, 9.80665f))
        engine.onTick(clock.nowNanos() + config.streamStaleNanos + 1)

        assertEquals(2, degradations.count { it.fatal }, "the watchdog did not re-arm")
    }

    @Test
    fun the_drift_baseline_outlives_the_candidate_that_was_descending_when_it_ended() {
        val engine = started()

        engine.play(aLongStaircaseWithThreeStumbles())

        val verdicts = events.mapNotNull {
            when (it) {
                is EngineEvent.CandidateRejected -> it.verdict
                is EngineEvent.FallDetected -> it.verdict
                else -> null
            }
        }
        assertEquals(3, verdicts.size, "expected three candidates, got ${verdicts.map { it.explanation }}")
        val measured = verdicts.map { it.features.pressureDeltaHpa }
        record("STAIRS-3", "pressureDeltaHpa per candidate: $measured")

        val gate = EngineConfig().minPressureDeltaHpa
        assertTrue(
            measured[0] >= gate,
            "the first stumble measured only ${measured[0]} hPa — the fixture is not descending " +
                "steeply enough for a cold baseline to mistake the slope for a step, so the " +
                "comparisons below have nothing to compare",
        )
        assertTrue(
            measured[1] < gate,
            "five minutes into the same descent the barometer still read ${measured[1]} hPa of " +
                "step: the baseline is not settling on the slope at all",
        )
        assertTrue(
            measured[2] < gate,
            "a stumble ten seconds after another one, on the same staircase, measured " +
                "${measured[2]} hPa of descent — at or over the $gate hPa a fall has to clear. " +
                "The drift baseline was restarted with the previous candidate and re-learned the " +
                "slope as a step.",
        )
    }

    private fun aLongStaircaseWithThreeStumbles() =
        signal(rateHz = 100, accelNoiseG = 0.006f) {
            rest(seconds = 5.0)
            descend(metres = 2.2f, overMillis = 15_000)
            stumbleWhileDescending()
            descend(metres = 45f, overMillis = 300_000)
            stumbleWhileDescending()
            descend(metres = 1.5f, overMillis = 10_000)
            stumbleWhileDescending()
        }

    private fun SignalBuilder.stumbleWhileDescending() {
        freefall(millis = 320, minG = 0.45f)
        impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
        descend(metres = 2.7f, overMillis = 18_000)
    }

    @Test
    fun snapshot_returns_the_window_sorted_by_timestamp_then_channel_code() {
        val engine = started()
        engine.play(signal(rateHz = 100, accelNoiseG = 0f) { rest(seconds = 6.0) })

        val centre = 3_000_000_000L
        val snapshot = engine.snapshotRingBuffer(centre, 1_000_000_000L, 1_000_000_000L)

        assertTrue(snapshot.isNotEmpty())
        assertTrue(snapshot.all { it.timestampNanos in (centre - 1_000_000_000L)..(centre + 1_000_000_000L) })
        val keys = snapshot.map { it.timestampNanos to it.channel.code }
        assertEquals(keys.sortedWith(compareBy({ it.first }, { it.second })), keys)
        assertTrue(snapshot.any { it.channel == SensorChannel.ACCELEROMETER })
        assertTrue(snapshot.any { it.channel == SensorChannel.PRESSURE })
    }

    @Test
    fun `reconfigure abandons the candidate in flight and applies the new thresholds`() {
        val engine = started()
        engine.play(
            signal(rateHz = 200, accelNoiseG = 0f, withBarometer = false) {
                rest(seconds = 2.0)
                freefall(millis = 320, minG = 0.45f)
            }.filter { it.timestampNanos <= 2_150_000_000L },
        )
        assertEquals(EngineState.FREEFALL_CANDIDATE, engine.state)

        engine.reconfigure(EngineConfig.forProfile(SensitivityProfile.LOW))

        assertEquals(EngineState.MONITORING, engine.state)
        assertEquals(SensitivityProfile.LOW, engine.config.sensitivityProfile)
        assertTrue(
            rejections.isEmpty(),
            "reconfigure invented a verdict: ${rejections.map { it.verdict.suppressionReason }}",
        )
        assertEquals(SamplingTier.VIGILANT, tiers.last())
    }

    @Test
    fun a_verdict_is_reached_within_the_impact_to_alarm_budget() {
        val engine = started()

        engine.play(humanFall())

        val verdict = falls.single().verdict
        val elapsedNanos = verdict.decidedAtNanos - verdict.impactTimestampNanos
        assertTrue(
            elapsedNanos <= 16_500_000_000L,
            "impact to verdict took ${elapsedNanos / 1_000_000} ms",
        )
        val config = EngineConfig()
        assertTrue(
            elapsedNanos >= config.impactAnalysisWindowNanos + config.immobilityWindowNanos,
            "the 0.8 s + 15 s windows cannot have been honoured in ${elapsedNanos / 1_000_000} ms",
        )
    }

    @Test
    fun a_stream_too_slow_to_escalate_is_degraded_but_still_detects_the_fall() {
        val engine = started()

        engine.play(humanFall(rateHz = 50))

        assertEquals(1, falls.size, "50 Hz lost the fall: ${rejections.map { it.verdict.explanation }}")
        assertTrue(
            degradations.any { !it.fatal && it.reason.contains("escalat") },
            "no escalation warning; got ${degradations.map { it.reason }}",
        )
        assertEquals(-1L, falls.single().verdict.features.impactPulseWidthNanos, "50 Hz cannot measure a pulse width")
    }

    @Test
    fun a_stream_already_fast_enough_is_not_reported_as_a_failed_escalation() {
        val engine = started()

        engine.play(humanFall(rateHz = 200))

        assertFalse(
            degradations.any { it.reason.contains("escalat") },
            "a 200 Hz stream was blamed for not escalating: ${degradations.map { it.reason }}",
        )
    }
}
