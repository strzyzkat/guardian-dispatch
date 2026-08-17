package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineEventSink
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import org.junit.jupiter.api.Test
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EngineSoakTest {
    private class Soak(private val config: EngineConfig = EngineConfig()) : EngineEventSink {
        val clock = VirtualClock()
        val scheduler = VirtualScheduler(clock)
        val engine = FallDetectionEngineImpl(config, clock, scheduler)

        var falls = 0
            private set
        var rejections = 0
            private set
        var heartbeats = 0
            private set

        var lastHeartbeat: EngineEvent.Heartbeat? = null
            private set

        var samplesFed = 0L
            private set

        var samplesFedAtLastHeartbeat = 0L
            private set

        var lastDegraded: String? = null
            private set

        val fallVerdicts: MutableList<FallVerdict> = mutableListOf()

        val firstFall: FallVerdict? get() = fallVerdicts.firstOrNull()
        val lastFall: FallVerdict? get() = fallVerdicts.lastOrNull()

        override fun onEngineEvent(event: EngineEvent) {
            when (event) {
                is EngineEvent.FallDetected -> {
                    falls++
                    fallVerdicts += event.verdict
                }
                is EngineEvent.CandidateRejected -> rejections++
                is EngineEvent.Heartbeat -> {
                    heartbeats++
                    lastHeartbeat = event
                    samplesFedAtLastHeartbeat = samplesFed
                }
                is EngineEvent.Degraded -> {
                    assertTrue(!event.fatal, "the engine went fatal mid-soak: ${event.reason}")
                    lastDegraded = event.reason
                }
                else -> Unit
            }
        }

        fun start(profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT) {
            engine.start(profile, this)
        }

        private var nextTickNanos = 0L

        fun feed(samples: List<ImuSample>, offsetNanos: Long) {
            for (sample in samples) {
                val at = sample.timestampNanos + offsetNanos
                ticksThrough(at - 1)
                if (at > clock.nowNanos()) clock.advanceTo(at)
                engine.onSample(sample.copy(timestampNanos = at))
                samplesFed++
                ticksThrough(at)
            }
        }

        private fun ticksThrough(targetNanos: Long) {
            while (nextTickNanos <= targetNanos) {
                if (nextTickNanos > clock.nowNanos()) clock.advanceTo(nextTickNanos)
                engine.onTick(nextTickNanos)
                nextTickNanos += TICK_PERIOD_NANOS
            }
        }

        fun bufferedSamples(): Int =
            engine.snapshotRingBuffer(clock.nowNanos(), WHOLE_BUFFER_NANOS, WHOLE_BUFFER_NANOS).size
    }

    private class Day(
        val soak: Soak,
        val start: Baseline,
        val end: Baseline,
        val stirs: Int,
    )

    @Suppress("LongMethod")
    private fun driveTheDay(): Day {
        val soak = Soak()
        soak.start()

        val quiet = quietMinute()
        val stir = nearFall()
        val fall = humanFall()

        val quietNanos = spanOf(quiet)
        val stirNanos = spanOf(stir)
        val fallNanos = spanOf(fall)

        var offset = 0L
        var stirsDone = 0
        var fallsDone = 0
        var baseline: Baseline? = null

        while (offset < DAY_NANOS) {
            when {
                fallsDone < FALL_AT_NANOS.size && offset >= FALL_AT_NANOS[fallsDone] -> {
                    soak.feed(fall, offset)
                    offset += fallNanos
                    fallsDone++

                    assertEquals(
                        EngineState.FALL_CONFIRMED,
                        soak.engine.state,
                        "fall $fallsDone did not confirm at hour ${offset / HOUR_NANOS}",
                    )
                    soak.engine.notifyCancelled(soak.clock.nowNanos())

                    val cooldownEnds = offset + EngineConfig().cooldownNanos + COOLDOWN_MARGIN_NANOS
                    while (offset < cooldownEnds) {
                        soak.feed(quiet, offset)
                        offset += quietNanos
                    }
                    assertEquals(
                        EngineState.MONITORING,
                        soak.engine.state,
                        "the engine did not come out of cooldown after fall $fallsDone",
                    )
                }

                stirsDone < ARMED_BURSTS_PER_DAY && offset >= stirAtNanos(stirsDone) -> {
                    soak.feed(stir, offset)
                    offset += stirNanos
                    stirsDone++
                }

                else -> {
                    soak.feed(quiet, offset)
                    offset += quietNanos
                }
            }

            if (baseline == null && offset >= BASELINE_AT_NANOS) baseline = takeBaseline(soak)
        }

        val start = assertNotNull(baseline, "the day never reached its baseline hour")
        val end = takeBaseline(soak)

        println(
            "SOAK day  | ${soak.samplesFed} samples, ${soak.heartbeats} heartbeats, " +
                "${soak.falls} falls, ${soak.rejections} rejected candidates",
        )
        println(
            "SOAK hold | timers ${start.pendingTimers}->${end.pendingTimers}, " +
                "buffered ${start.bufferedSamples}->${end.bufferedSamples}, " +
                "heap ${start.heapBytes / BYTES_PER_MEGABYTE}->${end.heapBytes / BYTES_PER_MEGABYTE} MB",
        )

        return Day(soak, start, end, stirsDone)
    }

    @Test
    fun a_day_of_sensing_leaks_nothing_and_corrupts_nothing() {
        val day = driveTheDay()
        val soak = day.soak
        val start = day.start
        val end = day.end
        val stirsDone = day.stirs

        assertEquals(FALL_AT_NANOS.size, soak.falls, "wrong number of falls over the day")
        assertTrue(
            soak.rejections >= stirsDone,
            "$stirsDone near-falls produced only ${soak.rejections} rejected candidates: the day " +
                "never opened a candidate, so it soaked the one path that allocates nothing",
        )
        assertEquals(ARMED_BURSTS_PER_DAY, stirsDone, "the day did not deliver its 20 ARMED bursts")
        assertEquals(EngineState.MONITORING, soak.engine.state, "the engine did not end the day monitoring")

        val beat = assertNotNull(soak.lastHeartbeat, "the engine stopped reporting")
        assertEquals(
            EngineState.MONITORING,
            beat.state,
            "the heartbeat says ${beat.state} while the engine says ${soak.engine.state} — the " +
                "watchdog would be reading a state nothing else agrees with",
        )
        assertEquals(0L, beat.droppedSamples, "the engine dropped samples over the day")
        assertEquals(
            soak.samplesFedAtLastHeartbeat,
            beat.samplesProcessed,
            "the engine accounts for ${beat.samplesProcessed} of the " +
                "${soak.samplesFedAtLastHeartbeat} samples it had been handed by then",
        )

        assertNothingLeaked(start, end)

        soakCorruptionAssertions(soak)
    }

    private fun assertNothingLeaked(start: Baseline, end: Baseline) {
        assertEquals(
            start.pendingTimers,
            end.pendingTimers,
            "the scheduler holds ${end.pendingTimers} tasks after a day and held " +
                "${start.pendingTimers} after an hour: a timer is armed and never cancelled",
        )
        assertEquals(0, end.pendingTimers, "the engine ended the day still owing the scheduler work")
        assertEquals(
            start.bufferedSamples,
            end.bufferedSamples,
            "the accelerometer ring buffer holds ${end.bufferedSamples} samples after a day and " +
                "held ${start.bufferedSamples} after an hour: it is not evicting",
        )

        val growth = end.heapBytes - start.heapBytes
        assertTrue(
            growth < HEAP_GROWTH_BUDGET_BYTES,
            "the heap grew ${growth / BYTES_PER_MEGABYTE} MB between hour 1 and hour 24 " +
                "(${start.heapBytes / BYTES_PER_MEGABYTE} MB -> ${end.heapBytes / BYTES_PER_MEGABYTE} MB), " +
                "budget ${HEAP_GROWTH_BUDGET_BYTES / BYTES_PER_MEGABYTE} MB",
        )
    }

    private fun soakCorruptionAssertions(soak: Soak) {
        soak.fallVerdicts.forEachIndexed { i, v ->
            println(
                "SOAK fall $i | dP=${v.features.pressureDeltaHpa} drop=${v.features.altitudeDropM} " +
                    "conf=${v.features.fallConfidence}",
            )
        }

        val early = assertNotNull(soak.firstFall, "no verdict from the hour-3 fall")
        val late = assertNotNull(soak.lastFall, "no verdict from the hour-22 fall")
        assertNull(late.suppressionReason, "the hour-22 fall was suppressed: ${late.explanation}")

        assertEquals(
            soak.fallVerdicts[1].features,
            late.features,
            "the same fall scored differently 11 hours later in the same run:\n" +
                "  hour 11: ${soak.fallVerdicts[1].explanation}\n" +
                "  hour 22: ${late.explanation}",
        )

        assertEquals(
            late.features,
            early.features.copy(
                pressureDeltaHpa = late.features.pressureDeltaHpa,
                altitudeDropM = late.features.altitudeDropM,
                pressureRateHpaPerS = late.features.pressureRateHpaPerS,
                fallConfidence = late.features.fallConfidence,
            ),
            "a day moved something other than the barometric baseline:\n" +
                "  hour 3:  ${early.explanation}\n" +
                "  hour 22: ${late.explanation}",
        )
        assertTrue(
            abs(early.features.pressureDeltaHpa - late.features.pressureDeltaHpa) < BAROMETRIC_SETTLING_HPA,
            "the drift baseline settled by ${abs(early.features.pressureDeltaHpa - late.features.pressureDeltaHpa)} " +
                "hPa over the day, which is more than a one-off float quantisation can explain",
        )
        assertEquals(early.isFall, late.isFall)
        assertEquals(early.suppressionReason, late.suppressionReason)
    }

    @Test
    fun a_day_old_engine_and_a_new_one_reach_the_same_verdict() {
        val fall = humanFall()

        val cold = Soak().run {
            start()
            feed(fall, 0L)
            assertNotNull(lastFall, "the cold engine did not detect the fall at all")
        }
        val warm = Soak().run {
            start()
            var offset = 0L
            val quiet = quietMinute()
            val quietNanos = spanOf(quiet)
            while (offset < HOUR_NANOS) {
                feed(quiet, offset)
                offset += quietNanos
            }
            feed(fall, offset)
            assertNotNull(lastFall, "the warm engine did not detect the fall at all")
        }

        assertEquals(cold.isFall, warm.isFall, "cold: ${cold.explanation}\nwarm: ${warm.explanation}")
        assertEquals(cold.suppressionReason, warm.suppressionReason)
        assertTrue(
            abs(cold.features.fallConfidence - warm.features.fallConfidence) < CONFIDENCE_TOLERANCE,
            "a warm barometric baseline moved the confidence from ${cold.features.fallConfidence} " +
                "to ${warm.features.fallConfidence}, which is more than the drift baseline can explain",
        )
    }

    private class Baseline(
        val pendingTimers: Int,
        val bufferedSamples: Int,
        val heapBytes: Long,
    )

    private fun takeBaseline(soak: Soak) = Baseline(
        pendingTimers = soak.scheduler.pendingCount,
        bufferedSamples = soak.bufferedSamples(),
        heapBytes = retainedHeapBytes(),
    )

    @Suppress("ExplicitGarbageCollectionCall")
    private fun retainedHeapBytes(): Long {
        val sentinel = WeakReference(Any())
        var attempts = 0
        while (sentinel.get() != null && attempts < GC_ATTEMPTS) {
            System.gc()
            attempts++
        }
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    private fun quietMinute(): List<ImuSample> = signal(
        rateHz = VIGILANT_RATE_HZ,
        withGyroscope = false,
        pressureRateHz = VIGILANT_PRESSURE_RATE_HZ,
        accelNoiseG = CONTRACT_NOISE_G,
    ) {
        rest(seconds = 20.0)
        gait(seconds = 20.0, cadenceHz = 1.8, amplitudeG = 0.12f)
        rest(seconds = 20.0)
    }

    private fun nearFall(): List<ImuSample> = signal(rateHz = ARMED_RATE_HZ, accelNoiseG = CONTRACT_NOISE_G) {
        rest(seconds = 3.0)
        gait(seconds = 6.0, cadenceHz = 1.6, amplitudeG = 0.10f)
        tilt(degrees = 45f, overMillis = 500)
        impact(peakG = 1.4f, pulseMillis = 220, tailMillis = 400)
        tilt(degrees = 45f, overMillis = 600)
        still(seconds = 20.0, respirationG = 0.01f)
    }

    private fun humanFall(): List<ImuSample> = signal(rateHz = ARMED_RATE_HZ, accelNoiseG = CONTRACT_NOISE_G) {
        rest(seconds = 3.0)
        gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.12f)
        freefall(millis = 320, minG = 0.45f)
        impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
        tilt(degrees = 85f, overMillis = 400)
        descend(metres = 1.1f, overMillis = 700)
        still(seconds = 20.0, respirationG = 0.01f)
    }

    private fun spanOf(samples: List<ImuSample>): Long = samples.last().timestampNanos + 1L

    private fun stirAtNanos(index: Int): Long = DAY_NANOS / ARMED_BURSTS_PER_DAY * index

    private companion object {
        const val HOUR_NANOS = 3_600_000_000_000L
        const val DAY_NANOS = 24 * HOUR_NANOS

        const val VIGILANT_RATE_HZ = 100
        const val VIGILANT_PRESSURE_RATE_HZ = 1

        const val ARMED_RATE_HZ = 200

        const val CONTRACT_NOISE_G = 0.004f

        const val ARMED_BURSTS_PER_DAY = 20

        val FALL_AT_NANOS = longArrayOf(3 * HOUR_NANOS, 11 * HOUR_NANOS, 22 * HOUR_NANOS)

        val TICK_PERIOD_NANOS = EngineConfig().immobilityEvaluationPeriodNanos

        const val COOLDOWN_MARGIN_NANOS = 1_000_000_000L

        const val BASELINE_AT_NANOS = HOUR_NANOS

        const val HEAP_GROWTH_BUDGET_BYTES = 48L * 1024L * 1024L
        const val BYTES_PER_MEGABYTE = 1024L * 1024L

        const val GC_ATTEMPTS = 20

        const val CONFIDENCE_TOLERANCE = 0.01f

        const val BAROMETRIC_SETTLING_HPA = 0.005f

        const val WHOLE_BUFFER_NANOS = 10 * 60 * 1_000_000_000L
    }
}
