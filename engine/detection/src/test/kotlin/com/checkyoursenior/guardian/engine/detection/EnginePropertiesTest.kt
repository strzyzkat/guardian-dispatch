package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.Random
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val POISON = floatArrayOf(
    Float.NaN,
    Float.POSITIVE_INFINITY,
    Float.NEGATIVE_INFINITY,
    Float.MAX_VALUE,
    -Float.MAX_VALUE,
    0f,
)

private fun duplicating(samples: List<ImuSample>, everyNth: Int): List<ImuSample> =
    buildList {
        samples.forEachIndexed { i, s ->
            add(s)
            if (i % everyNth == 0) add(s)
        }
    }

private fun regressing(samples: List<ImuSample>, everyNth: Int, byNanos: Long): List<ImuSample> =
    samples.mapIndexed { i, s ->
        if (i % everyNth == 0) s.copy(timestampNanos = s.timestampNanos - byNanos) else s
    }

private fun poisoning(samples: List<ImuSample>, everyNth: Int): List<ImuSample> =
    buildList {
        samples.forEachIndexed { i, s ->
            add(s)
            if (i % everyNth == 0) {
                add(
                    s.copy(
                        v0 = POISON[(i / everyNth) % POISON.size],
                        v1 = Float.NaN,
                        v2 = Float.NEGATIVE_INFINITY,
                    ),
                )
            }
        }
    }

class EnginePropertiesTest : EngineTestSupport() {
    @Test
    fun a_well_formed_stream_at_any_rate_leaves_the_engine_where_the_spec_says() {
        for (rateHz in listOf(50, 100, 200, 400)) {
            val run = Run(seed = rateHz.toLong())

            val engine = run.playFallAt(rateHz)

            assertEquals(
                EngineState.FALL_CONFIRMED,
                engine.state,
                "at $rateHz Hz: ${run.everyVerdict().map { it.explanation }}",
            )
            run.assertEveryEdgeIsDrawnInTheSpec()
        }
    }

    @Test
    fun duplicated_samples_do_not_crash_the_engine_or_change_which_verdict_it_reaches() {
        val clean = Run(seed = 1).verdictOf(humanFall())
        val duplicated = Run(seed = 2).verdictOf(duplicating(humanFall(), everyNth = 4))

        assertEquals(clean.isFall, duplicated.isFall, duplicated.explanation)
        assertEquals(clean.suppressionReason, duplicated.suppressionReason, duplicated.explanation)
    }

    @Test
    fun a_stream_whose_timestamps_regress_still_reaches_exactly_one_verdict() {
        val run = Run(seed = 3)

        run.playRegressingFall(everyNth = 7, byNanos = 2_000_000L)

        assertEquals(
            1,
            run.everyVerdict().size,
            "verdicts: ${run.everyVerdict().map { it.suppressionReason }}",
        )
        run.assertEveryEdgeIsDrawnInTheSpec()
    }

    @Test
    fun a_five_second_hole_in_the_stream_is_reported_as_a_fatal_degradation() {
        val engine = started()

        engine.play(
            signal(rateHz = 100) {
                rest(seconds = 4.0)
                gap(millis = 5_500)
                rest(seconds = 4.0)
            },
        )

        val fatal = degradations.filter { it.fatal }
        assertEquals(1, fatal.size, "degradations: ${degradations.map { it.reason }}")
        assertTrue(fatal.single().reason.startsWith("no samples for"), fatal.single().reason)
        assertEquals(EngineState.MONITORING, engine.state)
    }

    @Test
    fun the_stale_report_fires_once_per_hole_and_not_once_per_tick() {
        val engine = started()

        engine.play(
            signal(rateHz = 100) {
                rest(seconds = 2.0)
                gap(millis = 12_000)
                rest(seconds = 2.0)
                gap(millis = 5_500)
                rest(seconds = 1.0)
            },
        )

        assertEquals(2, degradations.count { it.fatal }, degradations.map { it.reason }.toString())
    }

    @Test
    fun a_barometer_still_ticking_does_not_hide_an_accelerometer_that_has_stopped() {
        val engine = started()
        val start = clock.nowNanos()

        var elapsed = 0L
        while (elapsed <= 6_000_000_000L) {
            clock.advanceBy(100_000_000L)
            elapsed += 100_000_000L
            engine.onSample(
                ImuSample(
                    timestampNanos = start + elapsed,
                    channel = SensorChannel.PRESSURE,
                    v0 = 1_013.2f,
                    v1 = 0f,
                    v2 = 0f,
                ),
            )
            engine.onTick(clock.nowNanos())
        }

        val fatal = degradations.filter { it.fatal }
        assertEquals(
            1,
            fatal.size,
            "a live barometer must not stand in for a dead accelerometer: ${degradations.map { it.reason }}",
        )
        assertTrue(fatal.single().reason.startsWith("no samples for"), fatal.single().reason)
    }

    @Test
    fun a_gap_shorter_than_the_stale_threshold_is_not_reported_at_all() {
        val engine = started()

        engine.play(
            signal(rateHz = 100) {
                rest(seconds = 2.0)
                gap(millis = 4_500)
                rest(seconds = 2.0)
            },
        )

        assertEquals(emptyList(), degradations.map { it.reason })
        assertEquals(EngineState.MONITORING, engine.state)
    }

    @Test
    fun nan_and_infinite_samples_change_nothing_whatsoever_about_the_verdict() {
        val clean = humanFall()
        val poisoned = poisoning(clean, everyNth = 5)

        val expected = Run(seed = 4).verdictOf(clean)
        val actual = Run(seed = 5).verdictOf(poisoned)

        assertSameVerdictBitForBit(expected, actual, "a stream with NaN and Inf samples woven in")
    }

    @Test
    fun poisoned_samples_are_counted_as_dropped_rather_than_silently_swallowed() {
        val engine = started()
        val stream = poisoning(humanFall(rateHz = 100, stillSeconds = 2.0), everyNth = 5)
        val poisonCount = stream.count { !it.v0.isFinite() || !it.v1.isFinite() || !it.v2.isFinite() }

        engine.play(stream)
        clock.advanceBy(EngineConfig().heartbeatPeriodNanos)
        engine.onTick(clock.nowNanos())

        val heartbeat = eventsOf<EngineEvent.Heartbeat>().last()
        assertEquals(poisonCount.toLong(), heartbeat.droppedSamples, "dropped")
        assertTrue(heartbeat.samplesProcessed > 0, "no sample survived: $heartbeat")
    }

    @Test
    fun any_input_at_all_leaves_the_engine_in_a_state_the_spec_draws() {
        val reached = mutableSetOf<EngineState>()

        for (seed in 1L..FUZZ_SEEDS) {
            val run = Run(seed)
            reached += run.fuzz()
        }

        assertEquals(
            EngineState.entries.toSet(),
            reached,
            "the fuzz never reached ${EngineState.entries.toSet() - reached}",
        )
    }

    @Test
    fun a_stopped_engine_stays_idle_no_matter_what_it_is_handed() {
        val engine = started()
        engine.play(humanFall(stillSeconds = 2.0))
        engine.stop()
        val eventsAtStop = events.size

        for (sample in humanFall()) engine.onSample(sample)
        clock.advanceBy(EngineConfig().heartbeatPeriodNanos)
        engine.onTick(clock.nowNanos())
        engine.notifyCancelled(clock.nowNanos())

        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(eventsAtStop, events.size, "a stopped engine emitted ${events.drop(eventsAtStop)}")
    }

    @Test
    fun the_same_stream_twice_produces_a_bit_identical_feature_vector() {
        for (case in determinismStreams()) {
            val first = Run(seed = 6).verdictOf(case.stream, case.fast)
            val second = Run(seed = 7).verdictOf(case.stream, case.fast)
            assertSameVerdictBitForBit(first, second, "${case.name}, replayed")
        }
    }

    @Test
    fun determinism_does_not_depend_on_the_locale_or_the_default_time_zone() {
        val defaultLocale = Locale.getDefault()
        val defaultZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Chatham"))
            val polish = Run(seed = 8).verdictOf(humanFall())

            Locale.setDefault(Locale.US)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val american = Run(seed = 9).verdictOf(humanFall())

            assertSameVerdictBitForBit(polish, american, "the same fall under pl-PL and en-US")
        } finally {
            Locale.setDefault(defaultLocale)
            TimeZone.setDefault(defaultZone)
        }
    }

    private class DeterminismCase(val name: String, val stream: List<ImuSample>, val fast: Boolean)

    private fun determinismStreams(): List<DeterminismCase> = listOf(
        DeterminismCase("a human fall", humanFall(), fast = false),
        DeterminismCase("a phone dropped on tile", deviceDrop(), fast = true),
        DeterminismCase("a human fall at 50 Hz", humanFall(rateHz = 50), fast = false),
    )

    private fun assertSameVerdictBitForBit(expected: FallVerdict, actual: FallVerdict, what: String) {
        for ((name, of) in FLOAT_FIELDS) {
            assertEquals(
                of(expected.features).toRawBits(),
                of(actual.features).toRawBits(),
                "$what: features.$name (${of(expected.features)} vs ${of(actual.features)})",
            )
        }
        assertEquals(expected.features, actual.features, "$what: FeatureVector")
        assertEquals(expected.isFall, actual.isFall, "$what: isFall")
        assertEquals(expected.suppressionReason, actual.suppressionReason, "$what: suppressionReason")
        assertEquals(expected.impactTimestampNanos, actual.impactTimestampNanos, "$what: impactTimestampNanos")
        assertEquals(expected.decidedAtNanos, actual.decidedAtNanos, "$what: decidedAtNanos")
        assertEquals(expected.explanation, actual.explanation, "$what: explanation")
    }

    private class Run(private val seed: Long) : EngineTestSupport() {
        private val random = Random(seed)

        private val lifecycleCalls: Boolean get() = seed % 2 == 0L

        fun everyVerdict(): List<FallVerdict> = falls.map { it.verdict } + rejections.map { it.verdict }

        fun verdictOf(samples: List<ImuSample>, fast: Boolean = false): FallVerdict {
            val engine = started(profile = if (fast) fastDevice else DeviceSensorProfile.CONSERVATIVE_DEFAULT)
            engine.play(samples)
            val verdicts = everyVerdict()
            assertEquals(1, verdicts.size, "expected one verdict, got ${verdicts.map { it.suppressionReason }}")
            assertEveryEdgeIsDrawnInTheSpec()
            return verdicts.single()
        }

        fun playFallAt(rateHz: Int): FallDetectionEngineImpl =
            started(profile = fastDevice).apply { play(humanFall(rateHz = rateHz)) }

        fun playRegressingFall(everyNth: Int, byNanos: Long) {
            started().play(regressing(humanFall(), everyNth, byNanos))
        }

        fun fuzz(): Set<EngineState> {
            val scenario = random.nextInt(SCENARIOS)
            val config = if (scenario == SLUMP) EngineConfig.forProfile(SensitivityProfile.FRAIL) else EngineConfig()
            val base = when (scenario) {
                SLUMP -> slump()
                DROP -> deviceDrop(rateHz = 400)
                else -> humanFall(rateHz = 100)
            }
            val engine = started(config, fastDevice)
            var clockNanos = drive(engine, base, offsetNanos = 0L, untilNanos = Long.MAX_VALUE)

            if (engine.state == EngineState.FALL_CONFIRMED) {
                call(engine, Api.CANCELLED, base.last(), clockNanos)

                val offset = clockNanos - base.first().timestampNanos + TICK_PERIOD_NANOS
                clockNanos = drive(engine, base, offset, untilNanos = clockNanos + config.cooldownNanos)

                clock.advanceBy(config.cooldownNanos + TICK_PERIOD_NANOS)
                call(engine, Api.TICK, base.last(), clock.nowNanos())
            }
            return visitedStates.toSet()
        }

        private fun drive(
            engine: FallDetectionEngineImpl,
            samples: List<ImuSample>,
            offsetNanos: Long,
            untilNanos: Long,
        ): Long {
            var clockNanos = clock.nowNanos()
            var seen = 0
            for (raw in samples) {
                val sample =
                    if (offsetNanos == 0L) raw else raw.copy(timestampNanos = raw.timestampNanos + offsetNanos)
                if (sample.timestampNanos > untilNanos) break
                clockNanos = maxOf(clockNanos, sample.timestampNanos)
                clock.advanceTo(clockNanos)

                call(engine, Api.SAMPLE, sample, clockNanos)
                perturb(engine, sample, clockNanos)
                if (++seen % TICK_EVERY == 0) call(engine, Api.TICK, sample, clockNanos)
            }
            return clockNanos
        }

        private fun perturb(engine: FallDetectionEngineImpl, sample: ImuSample, clockNanos: Long) {
            when (random.nextInt(PERTURBATION_ODDS)) {
                in DUPLICATE -> call(engine, Api.SAMPLE, sample, clockNanos)
                in GARBAGE -> call(engine, Api.SAMPLE, garbage(sample), clockNanos)
                in REGRESS -> {
                    val back = sample.copy(timestampNanos = sample.timestampNanos - REGRESSION)
                    call(engine, Api.SAMPLE, back, clockNanos)
                }
                in SNAPSHOT -> call(engine, Api.SNAPSHOT, sample, clockNanos)
                in CANCEL -> call(engine, Api.CANCELLED, sample, clockNanos)
                RECONFIGURE -> if (lifecycleCalls) call(engine, Api.RECONFIGURE, sample, clockNanos)
                STOP -> if (lifecycleCalls) call(engine, Api.STOP, sample, clockNanos)
                START -> if (lifecycleCalls) call(engine, Api.START, sample, clockNanos)
                else -> Unit
            }
        }

        private enum class Api { SAMPLE, TICK, SNAPSHOT, CANCELLED, RECONFIGURE, STOP, START }

        private fun call(engine: FallDetectionEngineImpl, api: Api, sample: ImuSample, clockNanos: Long) {
            val before = events.size
            when (api) {
                Api.SAMPLE -> engine.onSample(sample)
                Api.TICK -> engine.onTick(clockNanos)
                Api.SNAPSHOT -> engine.snapshotRingBuffer(clockNanos, SNAPSHOT_SPAN_NANOS, SNAPSHOT_SPAN_NANOS)
                Api.CANCELLED -> engine.notifyCancelled(clockNanos)
                Api.RECONFIGURE -> engine.reconfigure(engine.config)
                Api.STOP -> engine.stop()
                Api.START -> engine.start(fastDevice, sink)
            }
            assertTrue(engine.state in EngineState.entries, "state ${engine.state} is not an EngineState")
            val candidateFlow = api == Api.SAMPLE || api == Api.TICK || api == Api.CANCELLED
            assertEdgesIn(if (candidateFlow) SPEC_EDGES else LIFECYCLE_EDGES, from = before, what = api.name)
        }

        private fun garbage(near: ImuSample) = ImuSample(
            timestampNanos = near.timestampNanos + random.nextInt(GARBAGE_SPREAD_NANOS) - GARBAGE_SPREAD_NANOS / 2,
            channel = SensorChannel.entries[random.nextInt(SensorChannel.entries.size)],
            v0 = POISON[random.nextInt(POISON.size)],
            v1 = POISON[random.nextInt(POISON.size)],
            v2 = POISON[random.nextInt(POISON.size)],
            accuracy = SensorAccuracy.entries[random.nextInt(SensorAccuracy.entries.size)],
        )

        private fun slump() =
            signal(rateHz = 200, accelNoiseG = 0.004f) {
                rest(seconds = 3.0)
                gait(seconds = 7.0, cadenceHz = 1.6, amplitudeG = 0.10f)
                tilt(degrees = 28f, overMillis = 400)
                impact(peakG = 1.9f, pulseMillis = 70, tailMillis = 100)
                tilt(degrees = 60f, overMillis = 400)
                descend(metres = 0.9f, overMillis = 700)
                still(seconds = 20.0, respirationG = 0.01f)
            }

        fun assertEveryEdgeIsDrawnInTheSpec() = assertEdgesIn(SPEC_EDGES, from = 0, what = "the run")

        private fun assertEdgesIn(legal: Set<Pair<EngineState, EngineState>>, from: Int, what: String) {
            for (event in events.subList(from, events.size)) {
                if (event !is EngineEvent.StateChanged) continue
                assertTrue(
                    (event.from to event.to) in legal,
                    "$what: ${event.from} -> ${event.to} is an edge the state machine does not draw",
                )
            }
        }
    }

    private companion object {
        const val FUZZ_SEEDS = 16L
        const val TICK_EVERY = 20
        const val TICK_PERIOD_NANOS = 200_000_000L
        const val SNAPSHOT_SPAN_NANOS = 2_000_000_000L
        const val GARBAGE_SPREAD_NANOS = 20_000_000
        const val REGRESSION = 5_000_000L

        const val SCENARIOS = 3
        const val SLUMP = 0
        const val DROP = 1

        const val PERTURBATION_ODDS = 3_000
        val DUPLICATE = 0..74
        val GARBAGE = 75..149
        val REGRESS = 150..224
        val SNAPSHOT = 225..239
        val CANCEL = 240..242
        const val RECONFIGURE = 243
        const val STOP = 244
        const val START = 245

        val SPEC_EDGES: Set<Pair<EngineState, EngineState>> = setOf(
            EngineState.IDLE to EngineState.MONITORING,
            EngineState.MONITORING to EngineState.FREEFALL_CANDIDATE,
            EngineState.MONITORING to EngineState.IMPACT_ANALYSIS,
            EngineState.FREEFALL_CANDIDATE to EngineState.IMPACT_ANALYSIS,
            EngineState.FREEFALL_CANDIDATE to EngineState.MONITORING,
            EngineState.IMPACT_ANALYSIS to EngineState.IMMOBILITY_WATCH,
            EngineState.IMPACT_ANALYSIS to EngineState.MONITORING,
            EngineState.IMMOBILITY_WATCH to EngineState.FALL_CONFIRMED,
            EngineState.IMMOBILITY_WATCH to EngineState.MONITORING,
            EngineState.FALL_CONFIRMED to EngineState.COOLDOWN,
            EngineState.COOLDOWN to EngineState.MONITORING,
        )

        val LIFECYCLE_EDGES: Set<Pair<EngineState, EngineState>> =
            SPEC_EDGES +
                EngineState.entries.map { it to EngineState.IDLE } +
                EngineState.entries.map { it to EngineState.MONITORING }

        val FLOAT_FIELDS: List<Pair<String, (FeatureVector) -> Float>> = listOf(
            "freefallMinG" to { f: FeatureVector -> f.freefallMinG },
            "freefallDepthRatio" to { f: FeatureVector -> f.freefallDepthRatio },
            "impactPeakG" to { f: FeatureVector -> f.impactPeakG },
            "impactJerk" to { f: FeatureVector -> f.impactJerk },
            "impactEnergy" to { f: FeatureVector -> f.impactEnergy },
            "highFrequencyRatio" to { f: FeatureVector -> f.highFrequencyRatio },
            "peakAngularRateRadS" to { f: FeatureVector -> f.peakAngularRateRadS },
            "rotationAxisWanderDeg" to { f: FeatureVector -> f.rotationAxisWanderDeg },
            "totalRotationDeg" to { f: FeatureVector -> f.totalRotationDeg },
            "postureChangeDeg" to { f: FeatureVector -> f.postureChangeDeg },
            "pressureDeltaHpa" to { f: FeatureVector -> f.pressureDeltaHpa },
            "altitudeDropM" to { f: FeatureVector -> f.altitudeDropM },
            "pressureRateHpaPerS" to { f: FeatureVector -> f.pressureRateHpaPerS },
            "postImpactActivityG" to { f: FeatureVector -> f.postImpactActivityG },
            "immobilityRatio" to { f: FeatureVector -> f.immobilityRatio },
            "respirationBandEnergy" to { f: FeatureVector -> f.respirationBandEnergy },
            "fallConfidence" to { f: FeatureVector -> f.fallConfidence },
            "dropConfidence" to { f: FeatureVector -> f.dropConfidence },
        )
    }
}
