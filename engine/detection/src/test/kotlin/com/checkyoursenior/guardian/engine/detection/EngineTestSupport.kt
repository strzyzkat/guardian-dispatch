package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineEventSink
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallDetectionEngine
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue

abstract class EngineTestSupport {
    protected val clock = VirtualClock()
    protected val scheduler = VirtualScheduler(clock)
    protected val events = mutableListOf<EngineEvent>()
    protected val sink = EngineEventSink { events += it }

    protected fun engine(config: EngineConfig = EngineConfig()) =
        FallDetectionEngineImpl(config, clock, scheduler)

    protected fun started(
        config: EngineConfig = EngineConfig(),
        profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
    ): FallDetectionEngineImpl = engine(config).apply { start(profile, sink) }

    protected inline fun <reified T : EngineEvent> eventsOf(): List<T> = events.filterIsInstance<T>()

    protected val tiers: List<SamplingTier> get() = eventsOf<EngineEvent.TierRequested>().map { it.tier }
    protected val visitedStates: List<EngineState> get() = eventsOf<EngineEvent.StateChanged>().map { it.to }
    protected val rejections: List<EngineEvent.CandidateRejected> get() = eventsOf()
    protected val falls: List<EngineEvent.FallDetected> get() = eventsOf()
    protected val degradations: List<EngineEvent.Degraded> get() = eventsOf()

    protected fun assertNear(expected: Long, actual: Long, toleranceNanos: Long, what: String) {
        assertTrue(
            kotlin.math.abs(actual - expected) <= toleranceNanos,
            "$what: expected ${expected / 1_000_000} +/- ${toleranceNanos / 1_000_000} ms, " +
                "was ${actual / 1_000_000} ms",
        )
    }

    protected val soleReason: SuppressionReason?
        get() {
            assertEquals(
                1,
                rejections.size,
                "expected exactly one rejection, got ${rejections.map { it.verdict.suppressionReason }}",
            )
            return rejections.single().verdict.suppressionReason
        }

    protected fun record(label: String, verdict: FallVerdict) {
        val f = verdict.features
        record(label, verdict.explanation)
        record(
            label,
            String.format(
                Locale.ROOT,
                "        depth=%s delay=%s energy=%s hf=%s omega=%s | dP=%s dP/dt=%s | " +
                    "gait=%s steps=%d act=%s | impact->verdict %d ms",
                num(f.freefallDepthRatio),
                millis(f.impactDelayNanos),
                num(f.impactEnergy),
                num(f.highFrequencyRatio),
                num(f.peakAngularRateRadS),
                num(f.pressureDeltaHpa),
                num(f.pressureRateHpaPerS),
                f.preFallGaitDetected,
                f.preFallStepCount,
                num(f.postImpactActivityG),
                (verdict.decidedAtNanos - verdict.impactTimestampNanos) / NANOS_PER_MILLI,
            ),
        )
    }

    protected fun record(label: String, line: String) {
        println("$label | $line")
    }

    private fun num(value: Float): String =
        if (value.isNaN()) "n/a" else String.format(Locale.ROOT, "%.3f", value)

    private fun millis(nanos: Long): String = if (nanos < 0) "n/a" else "${nanos / NANOS_PER_MILLI}ms"

    protected enum class Delivery {
        LIVE,

        BATCHED,

        BATCHED_UNTIL_ARMED,
    }

    protected fun FallDetectionEngine.play(
        samples: List<ImuSample>,
        delivery: Delivery = Delivery.LIVE,
        batchNanos: Long = DEFAULT_BATCH_NANOS,
        tickPeriodNanos: Long = EngineConfig().immobilityEvaluationPeriodNanos,
        arrivalDelayNanos: (ImuSample) -> Long = { 0L },
    ) {
        var nextTickNanos = 0L
        var nextBatchNanos = batchNanos
        var lastArrivalNanos = Long.MIN_VALUE
        var batching = delivery != Delivery.LIVE
        val held = ArrayList<ImuSample>()

        fun ticksThrough(targetNanos: Long) {
            while (nextTickNanos <= targetNanos) {
                if (nextTickNanos > clock.nowNanos()) clock.advanceTo(nextTickNanos)
                onTick(nextTickNanos)
                nextTickNanos += tickPeriodNanos
            }
        }

        fun advanceTo(atNanos: Long) {
            if (atNanos > clock.nowNanos()) clock.advanceTo(atNanos)
        }

        fun handOver(atNanos: Long) {
            ticksThrough(atNanos - 1)
            advanceTo(atNanos)
            for (queued in held) onSample(queued)
            held.clear()
            ticksThrough(atNanos)
            if (delivery == Delivery.BATCHED_UNTIL_ARMED && SamplingTier.ARMED in tiers) batching = false
        }

        for (sample in samples) {
            val arrival = maxOf(sample.timestampNanos + arrivalDelayNanos(sample), lastArrivalNanos)
            lastArrivalNanos = arrival
            while (batching && arrival >= nextBatchNanos) {
                handOver(nextBatchNanos)
                nextBatchNanos += batchNanos
            }
            if (batching) {
                held += sample
            } else {
                held += sample
                handOver(arrival)
            }
        }
        if (held.isNotEmpty()) handOver(maxOf(nextBatchNanos, lastArrivalNanos))
    }

    protected fun humanFall(
        rateHz: Int = 200,
        stillSeconds: Double = 20.0,
        moveAtSeconds: Double = -1.0,
        withBarometer: Boolean = true,
    ) =
        signal(rateHz = rateHz, accelNoiseG = 0.004f, withBarometer = withBarometer) {
            rest(seconds = 3.0)
            gait(seconds = 6.0, cadenceHz = 1.8, amplitudeG = 0.12f)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            descend(metres = 1.1f, overMillis = 700)
            if (moveAtSeconds > 0) {
                still(seconds = moveAtSeconds, respirationG = 0.01f)
                move(seconds = 5.0)
                still(seconds = stillSeconds, respirationG = 0.01f)
            } else {
                still(seconds = stillSeconds, respirationG = 0.01f)
            }
        }

    protected val fastDevice = DeviceSensorProfile(
        id = "fast-imu",
        sensors = listOf(
            SensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 2_000f, 300, 0.03f),
            SensorSpec(SensorChannel.GYROSCOPE, 34.9f, 0.001f, 2_000f, 300, 0.008f),
            SensorSpec(SensorChannel.PRESSURE, 1100f, 0.01f, 10f, 0, 0.02f),
        ),
    )

    protected fun deviceDrop(rateHz: Int = 2_000) =
        signal(rateHz = rateHz, accelNoiseG = 0.002f) {
            rest(seconds = 4.0)
            freefall(millis = 450, minG = 0.05f)
            impact(
                peakG = 200f,
                pulseMillis = 4,
                reboundPeaks = 2,
                reboundDecay = 0.07f,
                ringingHz = 30.0,
                ringingAmplitudeG = 6f,
                tailMillis = 300,
            )
            tumble(seconds = 0.25, peakRateRadS = 20f)
            tilt(degrees = 90f, overMillis = 150)
            still(seconds = 18.0, respirationG = 0f)
        }

    companion object {
        const val DEFAULT_BATCH_NANOS = 1_000_000_000L

        const val NANOS_PER_MILLI = 1_000_000L
    }
}
